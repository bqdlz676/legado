package io.legado.app.core.host.searchenginelist

import io.legado.app.core.host.searchenginelist.EngineEvent
import io.legado.app.core.host.searchenginelist.EngineItem
import io.legado.app.core.host.searchenginelist.EngineState
import io.legado.app.core.host.searchenginelist.SearchEngineListStatsRecorder

/**
 * 引擎列表态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：空列表与「有引擎但含兜底 / 冲突裁决」
 * 是两种交互分流（空态提示 vs 正常上屏 + 弱降级），视觉层必须按态区分。
 */
sealed interface EngineHostState {

    /** 数据齐备，无兜底名、无序号冲突。 */
    data class Ready(
        val snapshot: EngineState,
    ) : EngineHostState

    /** 出现过空白名兜底或序号冲突；[fallbackIds] 留痕兜底条目，[hasStableTie] 留痕冲突裁决。 */
    data class Degraded(
        val snapshot: EngineState,
        val fallbackIds: List<String>,
        val hasStableTie: Boolean,
    ) : EngineHostState

    /** 零引擎：列表为空，但数据链路正常。 */
    data class Empty(
        val snapshot: EngineState,
    ) : EngineHostState

    /** 数据缺失：携带可读原因，等待下一次 DataReady 恢复。 */
    data class Failed(
        val reason: String,
    ) : EngineHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class EngineMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的引擎列表态
 * @param mark 判定标记；INVALID 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class EngineResult(
    val state: EngineHostState,
    val mark: EngineMark,
    val reason: String?,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [EngineHostState] 一一对应。 */
enum class EngineStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索引擎列表状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - 全部引擎禁用时 [EngineEvent.Select] 被拒；禁用态引擎不可被选中。
 * - 序号冲突按 id 字典序稳定排序（确定性），计 stabled。
 * - [EngineEvent.Reorder] 到不存在的 id 被拒；[EngineEvent.SetEnabled] 同口径。
 * - 展示名空白用 id 占位，计 fallback。
 *
 * 本包事件集合内无失败入口，[EngineHostState.Failed] 分支为契约对称预留，当前不可达。
 */
class SearchEngineListHost {

    private var engines: MutableList<EngineItem> = mutableListOf()
    private var currentId: String? = null
    private val fallbackIds: MutableList<String> = mutableListOf()
    private var hasStableTie: Boolean = false
    private var state: EngineHostState = EngineHostState.Empty(
        EngineState(emptyList(), null),
    )
    private val recorder = SearchEngineListStatsRecorder()

    /** 投递一个引擎列表事件，返回迁移回执。 */
    fun accept(event: EngineEvent): EngineResult {
        recorder.recordEvent()
        return when (event) {
            is EngineEvent.DataReady -> onDataReady(event.list)
            is EngineEvent.SetEnabled -> onSetEnabled(event.id, event.on)
            is EngineEvent.Reorder -> onReorder(event.id, event.newOrder)
            is EngineEvent.Select -> onSelect(event.id)
            is EngineEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): EngineHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): EngineStage = when (state) {
        is EngineHostState.Ready -> EngineStage.Ready
        is EngineHostState.Degraded -> EngineStage.Degraded
        is EngineHostState.Empty -> EngineStage.Empty
        is EngineHostState.Failed -> EngineStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SearchEngineListStats = recorder.snapshot()

    private fun onDataReady(list: List<EngineItem>): EngineResult {
        val normalized = mutableListOf<EngineItem>()
        for (raw in list) {
            if (raw.name.isBlank()) {
                recorder.recordFallback()
                fallbackIds.add(raw.id)
                normalized.add(raw.copy(name = raw.id))
            } else {
                normalized.add(raw)
            }
        }
        engines = normalized
        sortAndDetectTie()
        rebuild()
        return EngineResult(state, EngineMark.OK, null)
    }

    private fun onSetEnabled(id: String, on: Boolean): EngineResult {
        val index = engines.indexOfFirst { it.id == id }
        if (index < 0) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return EngineResult(state, EngineMark.INVALID, "引擎不存在：$id")
        }
        val old = engines[index]
        engines[index] = old.copy(enabled = on)
        if (!on && currentId == id) {
            currentId = null
        }
        rebuild()
        return EngineResult(state, EngineMark.OK, null)
    }

    private fun onReorder(id: String, newOrder: Int): EngineResult {
        val index = engines.indexOfFirst { it.id == id }
        if (index < 0) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return EngineResult(state, EngineMark.INVALID, "引擎不存在：$id")
        }
        engines[index] = engines[index].copy(order = newOrder)
        sortAndDetectTie()
        rebuild()
        return EngineResult(state, EngineMark.OK, null)
    }

    private fun onSelect(id: String): EngineResult {
        val target = engines.firstOrNull { it.id == id }
        if (target == null) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return EngineResult(state, EngineMark.INVALID, "引擎不存在：$id")
        }
        if (!target.enabled) {
            recorder.recordRejected()
            return EngineResult(state, EngineMark.INVALID, "引擎已禁用：$id")
        }
        if (engines.all { !it.enabled }) {
            recorder.recordRejected()
            return EngineResult(state, EngineMark.INVALID, "全部引擎已禁用")
        }
        currentId = id
        rebuild()
        return EngineResult(state, EngineMark.OK, null)
    }

    private fun onReset(): EngineResult {
        engines.clear()
        currentId = null
        fallbackIds.clear()
        hasStableTie = false
        rebuild()
        return EngineResult(state, EngineMark.OK, null)
    }

    /** 按 order 升序、序号冲突按 id 字典序稳定排序；检测到冲突计 stabled。 */
    private fun sortAndDetectTie() {
        val sorted = engines.sortedWith(
            compareBy<EngineItem> { it.order }
                .thenBy { it.id },
        )
        engines = sorted.toMutableList()
        val tie = engines.zipWithNext().any { pair -> pair.first.order == pair.second.order }
        hasStableTie = tie
        if (tie) {
            recorder.recordStabled()
        }
    }

    private fun rebuild() {
        val snapshot = EngineState(engines.toList(), currentId)
        val next = when {
            engines.isEmpty() -> EngineHostState.Empty(snapshot)
            fallbackIds.isNotEmpty() || hasStableTie -> EngineHostState.Degraded(
                snapshot,
                fallbackIds.toList(),
                hasStableTie,
            )
            else -> EngineHostState.Ready(snapshot)
        }
        state = next
    }
}
