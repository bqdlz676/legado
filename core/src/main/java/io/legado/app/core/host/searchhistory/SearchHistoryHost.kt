package io.legado.app.core.host.searchhistory

import io.legado.app.core.host.searchhistory.HistoryEntry
import io.legado.app.core.host.searchhistory.HistoryEvent
import io.legado.app.core.host.searchhistory.HistoryState
import io.legado.app.core.host.searchhistory.SearchHistoryStatsRecorder
import kotlin.math.max

/**
 * 历史态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：空历史与「数据链路失败」是两种交互兜底
 * （空态插画 vs 失败重试），视觉层必须按态分流，不能靠集合为空猜。
 */
sealed interface HistoryHostState {

    /** 数据齐备，无非法配置、无兜底落桶。 */
    data class Ready(
        val snapshot: HistoryState,
    ) : HistoryHostState

    /** 出现过非法配置（容量越界回落）；[invalidNotes] 留痕说明。 */
    data class Degraded(
        val snapshot: HistoryState,
        val invalidNotes: List<String>,
    ) : HistoryHostState

    /** 零历史：列表为空，但数据链路正常。 */
    data class Empty(
        val snapshot: HistoryState,
    ) : HistoryHostState

    /** 数据缺失：携带可读原因，等待下一次 DataReady 恢复。 */
    data class Failed(
        val reason: String,
    ) : HistoryHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class HistoryMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的历史态
 * @param mark 判定标记；INVALID 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class HistoryResult(
    val state: HistoryHostState,
    val mark: HistoryMark,
    val reason: String?,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [HistoryHostState] 一一对应。 */
enum class HistoryStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索历史状态机（纯 JVM，无渲染、无存储、不读系统时钟）。
 *
 * 迁移口径：
 * - 关键词归一：首尾 trim、连续空白折叠为单空格、小写归一；同键只留一条。
 * - 重复记录只刷新 usedAtMs、hits +1，计 merged；空关键词计 rejected。
 * - 超容量按 usedAtMs 最旧者逐出（同时刻按 keyword 字典序最前），计 evicted。
 * - 容量下限 5；SetCapacity 小于 5 回落 5，计 invalid。
 * - 上屏顺序：usedAtMs 降序（最新在前），同时刻按 keyword 字典序升序。
 *
 * 本包事件集合内无失败入口，[HistoryHostState.Failed] 分支为契约对称预留，当前不可达。
 */
class SearchHistoryHost {

    private companion object {
        const val MIN_CAPACITY = 5
        const val DEFAULT_CAPACITY = 20
    }

    private var entries: MutableList<HistoryEntry> = mutableListOf()
    private var capacity: Int = DEFAULT_CAPACITY
    private val invalidNotes: MutableList<String> = mutableListOf()
    private var state: HistoryHostState = HistoryHostState.Empty(
        HistoryState(emptyList(), DEFAULT_CAPACITY),
    )
    private val recorder = SearchHistoryStatsRecorder()

    /** 投递一个历史事件，返回迁移回执。 */
    fun accept(event: HistoryEvent): HistoryResult {
        recorder.recordEvent()
        return when (event) {
            is HistoryEvent.DataReady -> onDataReady(event.list)
            is HistoryEvent.Record -> onRecord(event.keyword, event.nowMs)
            is HistoryEvent.Remove -> onRemove(event.keyword)
            is HistoryEvent.Clear -> onClear()
            is HistoryEvent.SetCapacity -> onSetCapacity(event.n)
            is HistoryEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): HistoryHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): HistoryStage = when (state) {
        is HistoryHostState.Ready -> HistoryStage.Ready
        is HistoryHostState.Degraded -> HistoryStage.Degraded
        is HistoryHostState.Empty -> HistoryStage.Empty
        is HistoryHostState.Failed -> HistoryStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SearchHistoryStats = recorder.snapshot()

    private fun onDataReady(list: List<HistoryEntry>): HistoryResult {
        val merged = LinkedHashMap<String, HistoryEntry>()
        for (raw in list) {
            val norm = normalize(raw.keyword)
            if (norm.isEmpty()) continue
            val old = merged[norm]
            if (old == null) {
                merged[norm] = HistoryEntry(norm, raw.usedAtMs, raw.hits)
            } else {
                merged[norm] = HistoryEntry(
                    norm,
                    max(old.usedAtMs, raw.usedAtMs),
                    old.hits + raw.hits,
                )
            }
        }
        entries = merged.values.toMutableList()
        evictOverflow()
        rebuild()
        return HistoryResult(state, HistoryMark.OK, null)
    }

    private fun onRecord(raw: String, nowMs: Long): HistoryResult {
        val norm = normalize(raw)
        if (norm.isEmpty()) {
            recorder.recordRejected()
            return HistoryResult(state, HistoryMark.INVALID, "空关键词被拒：$raw")
        }
        val index = entries.indexOfFirst { it.keyword == norm }
        if (index >= 0) {
            val old = entries[index]
            entries[index] = old.copy(usedAtMs = nowMs, hits = old.hits + 1)
            recorder.recordMerged()
        } else {
            entries.add(HistoryEntry(norm, nowMs, 1))
        }
        evictOverflow()
        rebuild()
        return HistoryResult(state, HistoryMark.OK, null)
    }

    private fun onRemove(raw: String): HistoryResult {
        val norm = normalize(raw)
        val index = entries.indexOfFirst { it.keyword == norm }
        if (index < 0) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return HistoryResult(state, HistoryMark.INVALID, "历史词不存在：$norm")
        }
        entries.removeAt(index)
        rebuild()
        return HistoryResult(state, HistoryMark.OK, null)
    }

    private fun onClear(): HistoryResult {
        entries.clear()
        rebuild()
        return HistoryResult(state, HistoryMark.OK, null)
    }

    private fun onSetCapacity(n: Int): HistoryResult {
        if (n < MIN_CAPACITY) {
            capacity = MIN_CAPACITY
            recorder.recordInvalid()
            invalidNotes.add("容量 $n 小于下限 $MIN_CAPACITY，回落 $MIN_CAPACITY")
        } else {
            capacity = n
        }
        evictOverflow()
        rebuild()
        return HistoryResult(state, HistoryMark.OK, null)
    }

    private fun onReset(): HistoryResult {
        entries.clear()
        capacity = DEFAULT_CAPACITY
        invalidNotes.clear()
        rebuild()
        return HistoryResult(state, HistoryMark.OK, null)
    }

    /** 超容量逐出：挑 usedAtMs 最旧者（同时刻 keyword 字典序最前）逐条移除。 */
    private fun evictOverflow() {
        while (entries.size > capacity) {
            // 用 minWithOrNull + compareBy 而非 minByOrNull：后者要求返回 Comparable，
            // 返回 Pair 会让泛型 R 无法推断（实测 CI 报 Cannot infer type for 'R'）。
            val victimIndex = entries.indices.minWithOrNull(
                compareBy({ entries[it].usedAtMs }, { entries[it].keyword }),
            ) ?: break
            entries.removeAt(victimIndex)
            recorder.recordEvicted()
        }
    }

    /** 关键词归一：首尾 trim、连续空白折叠、小写；不做同义词扩展。 */
    private fun normalize(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    private fun rebuild() {
        val sorted = entries.sortedWith(
            compareByDescending<HistoryEntry> { it.usedAtMs }
                .thenBy { it.keyword },
        )
        entries = sorted.toMutableList()
        val snapshot = HistoryState(entries.toList(), capacity)
        val next = when {
            entries.isEmpty() -> HistoryHostState.Empty(snapshot)
            invalidNotes.isNotEmpty() -> HistoryHostState.Degraded(
                snapshot,
                invalidNotes.toList(),
            )
            else -> HistoryHostState.Ready(snapshot)
        }
        state = next
    }
}
