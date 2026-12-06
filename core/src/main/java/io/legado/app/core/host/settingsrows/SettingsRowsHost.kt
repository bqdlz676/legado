package io.legado.app.core.host.settingsrows

import io.legado.app.core.host.settingsrows.RowKind
import io.legado.app.core.host.settingsrows.RowsEvent
import io.legado.app.core.host.settingsrows.RowsState
import io.legado.app.core.host.settingsrows.SettingRow
import io.legado.app.core.host.settingsrows.SettingsRowsStats
import io.legado.app.core.host.settingsrows.SettingsRowsStatsRecorder

/**
 * 设置行卡宿主四态：Ready / Degraded（有重复合并或空组隐藏）/ Empty（过滤后零可见行）/ Failed。
 *
 * 为什么不用空集合猜态：「过滤后一行不剩」与「数据没回来」是两种兜底（空态插画 vs
 * 失败重试），视觉层必须按态分流。
 */
sealed interface RowsHostState {

    /** 数据齐备，无合并 / 隐藏支路。 */
    data class Ready(
        val snapshot: RowsState,
    ) : RowsHostState

    /** 发生过重复合并或空组隐藏；[deduped] / [hiddenGroups] 为累计计数。 */
    data class Degraded(
        val snapshot: RowsState,
        val deduped: Int,
        val hiddenGroups: Int,
    ) : RowsHostState

    /** 零可见行：数据链路正常，只是过滤 / 空组后没有可展示行。 */
    data class Empty(
        val snapshot: RowsState,
    ) : RowsHostState

    /** 数据缺失：携带可读原因，等待下一次 DataReady 恢复。 */
    data class Failed(
        val reason: String,
    ) : RowsHostState
}

/** 事件处置标记：PLAIN 常规；CONSUMED 被消费；REJECTED 规则拦截；INVALID 引用不存在。 */
enum class RowsMark {

    PLAIN,
    CONSUMED,
    REJECTED,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 是否被消费 + 可读原因；被拒时状态保持原样。
 *
 * @property consumed true = 事件被本行分派消费；false = 未消费（HEADER / 禁用 / 非法引用）。
 */
data class RowsResult(
    val state: RowsHostState,
    val mark: RowsMark,
    val consumed: Boolean,
    val reason: String?,
)

/**
 * 设置行卡状态机（纯 JVM，无渲染、无持久化）。
 *
 * 迁移口径（对应派单 §2 判据）：
 * - 重复 id 只保留首条；空分组（仅 HEADER 或零行）自动隐藏。
 * - 搜索按 title + subtitle 子串、大小写不敏感；组内无命中则整组隐藏。
 * - 点击分派：SWITCH 翻转、TRI_STATE 三态循环、SLIDER / CHOICE / ACTION 只报事件不改值；
 *   HEADER 与 enabled=false 一律驳回。
 * - 折叠只改可见性，行值留在内部映射里；展开从原始行恢复，不靠重建默认值。
 */
class SettingsRowsHost {

    private var groupOrder: List<String> = emptyList()
    private var master: List<SettingRow> = emptyList()
    private var collapsed: Set<String> = emptySet()
    private var query: String = ""
    private val values: MutableMap<String, Int> = mutableMapOf()
    private var degraded: Boolean = false
    private var state: RowsHostState = RowsHostState.Empty(
        RowsState(emptyList(), emptyList(), emptySet(), ""),
    )
    private val recorder = SettingsRowsStatsRecorder()

    /** 投递一个行卡事件，返回迁移回执。 */
    fun accept(event: RowsEvent): RowsResult {
        recorder.recordEvent()
        return when (event) {
            is RowsEvent.DataReady -> onDataReady(event)
            is RowsEvent.DataMissing -> onDataMissing(event.reason)
            is RowsEvent.Search -> onSearch(event.q)
            RowsEvent.ClearSearch -> onClearSearch()
            is RowsEvent.Collapse -> onCollapse(event.groupId)
            is RowsEvent.Expand -> onExpand(event.groupId)
            is RowsEvent.Click -> onClick(event.rowId)
            RowsEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SettingsRowsStats = recorder.snapshot()

    /** 读指定行的当前值；SWITCH 为 0/1，TRI_STATE 为 0/1/2，其余行类型返回 null。 */
    fun valueOf(rowId: String): Int? = values[rowId]

    private fun onDataReady(event: RowsEvent.DataReady): RowsResult {
        groupOrder = event.groups
        val kept = mutableListOf<SettingRow>()
        val seen = mutableSetOf<String>()
        for (row in event.rows) {
            if (!seen.add(row.id)) {
                recorder.recordDeduped()
                continue
            }
            kept.add(row)
        }
        master = kept
        values.clear()
        for (row in kept) {
            if (row.kind == RowKind.SWITCH || row.kind == RowKind.TRI_STATE) {
                values[row.id] = 0
            }
        }
        collapsed = emptySet()
        query = ""
        val hidden = groupOrder.count { g -> master.none { it.groupId == g && it.kind != RowKind.HEADER } }
        repeat(hidden) { recorder.recordHiddenGroup() }
        degraded = recorder.snapshot().deduped > 0 || recorder.snapshot().hiddenGroups > 0
        rebuild()
        return RowsResult(state, RowsMark.PLAIN, true, null)
    }

    private fun onDataMissing(reason: String): RowsResult {
        state = RowsHostState.Failed(reason)
        return RowsResult(state, RowsMark.PLAIN, true, reason)
    }

    private fun onSearch(q: String): RowsResult {
        failedGuard()?.let { return it }
        query = q.trim()
        rebuild()
        return RowsResult(state, RowsMark.PLAIN, true, null)
    }

    private fun onClearSearch(): RowsResult {
        failedGuard()?.let { return it }
        query = ""
        rebuild()
        return RowsResult(state, RowsMark.PLAIN, true, null)
    }

    private fun onCollapse(groupId: String): RowsResult {
        failedGuard()?.let { return it }
        if (groupId !in groupOrder) {
            recorder.recordInvalid()
            return RowsResult(state, RowsMark.INVALID, false, "分组 $groupId 不存在，无法折叠")
        }
        collapsed = collapsed + groupId
        rebuild()
        return RowsResult(state, RowsMark.PLAIN, true, null)
    }

    private fun onExpand(groupId: String): RowsResult {
        failedGuard()?.let { return it }
        collapsed = collapsed - groupId
        rebuild()
        return RowsResult(state, RowsMark.PLAIN, true, null)
    }

    private fun onClick(rowId: String): RowsResult {
        failedGuard()?.let { return it }
        val row = master.firstOrNull { it.id == rowId }
            ?: run {
                recorder.recordInvalid()
                return RowsResult(state, RowsMark.INVALID, false, "行 $rowId 不存在")
            }
        if (row.kind == RowKind.HEADER) {
            recorder.recordRejected()
            return RowsResult(state, RowsMark.REJECTED, false, "HEADER 行不可点击")
        }
        if (!row.enabled) {
            recorder.recordRejected()
            return RowsResult(state, RowsMark.REJECTED, false, "行 $rowId 已禁用，点击被驳回")
        }
        when (row.kind) {
            RowKind.SWITCH -> {
                val v = values[row.id] ?: 0
                values[row.id] = 1 - v
            }
            RowKind.TRI_STATE -> {
                val v = values[row.id] ?: 0
                values[row.id] = (v + 1) % 3
            }
            RowKind.SLIDER,
            RowKind.CHOICE,
            RowKind.ACTION -> Unit
            RowKind.HEADER -> Unit
        }
        rebuild()
        return RowsResult(state, RowsMark.CONSUMED, true, null)
    }

    private fun onReset(): RowsResult {
        groupOrder = emptyList()
        master = emptyList()
        collapsed = emptySet()
        query = ""
        values.clear()
        degraded = false
        state = RowsHostState.Empty(RowsState(emptyList(), emptyList(), emptySet(), ""))
        return RowsResult(state, RowsMark.PLAIN, true, null)
    }

    /** Failed 态拦截：除数据事件外一律驳回；返回 null 表示不在 Failed 态。 */
    private fun failedGuard(): RowsResult? {
        if (state !is RowsHostState.Failed) return null
        recorder.recordInvalid()
        recorder.recordRejected()
        return RowsResult(state, RowsMark.INVALID, false, "数据缺失态，事件被驳回")
    }

    private fun rebuild() {
        val filtered = if (query.isEmpty()) {
            master
        } else {
            master.filter { matches(it, query) }
        }
        val visibleGroups = groupOrder.filter { g ->
            filtered.any { it.groupId == g && it.kind != RowKind.HEADER }
        }
        val extraGroups = filtered.map { it.groupId }.distinct().filter { it !in groupOrder }
        val allGroups = visibleGroups + extraGroups
        val visibleRows = filtered.filter { it.groupId in allGroups && it.groupId !in collapsed }
        val snapshot = RowsState(allGroups, visibleRows, collapsed, query)
        state = when {
            visibleRows.isEmpty() -> RowsHostState.Empty(snapshot)
            degraded -> RowsHostState.Degraded(
                snapshot,
                recorder.snapshot().deduped,
                recorder.snapshot().hiddenGroups,
            )
            else -> RowsHostState.Ready(snapshot)
        }
    }

    private fun matches(row: SettingRow, q: String): Boolean =
        row.title.contains(q, ignoreCase = true) ||
            row.subtitle?.contains(q, ignoreCase = true) == true
}
