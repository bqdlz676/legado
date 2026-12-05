package io.legado.app.ui.timeline

/**
 * FU-245 党史时间轴宿主（乙-5 党史轴，挂载 D19）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-245。
 * 三态同 FU-242；条目必须带出处字段：缺出处 → 该条不显示，计入 “N 条缺出处”。
 *
 * 依赖现状（2026-12-05 工作树核查）：FU-246 根据地多边形 `core/.../campaign/GeoPolygon.kt`
 * 零命中，属【前置件缺失】；本件留只读适配壳，不造条目数据。
 *
 * 边界：Store 不持 View、不 startActivity；状态不可变；副作用登记回调。
 */

/** 单条党史条目；source 为出处字段，空白即缺出处。 */
data class HistoryEntry(
    val id: String,
    val dateText: String,
    val event: String,
    val source: String?,
)

/** 不可变宿主状态。 */
data class HistoryState(
    val phase: TimelinePhase,
    val entries: List<HistoryEntry>,
    val missingSourceCount: Int,
    val selected: Int?,
    val error: String?,
) {
    /** 缺出处汇总文案：0 条给空串，否则 “N 条缺出处”。 */
    val missingSourceSummary: String
        get() = if (missingSourceCount == 0) "" else "${missingSourceCount} 条缺出处"

    companion object {
        val EMPTY: HistoryState = HistoryState(
            phase = TimelinePhase.EMPTY,
            entries = emptyList(),
            missingSourceCount = 0,
            selected = null,
            error = null,
        )
    }
}

/** 宿主动作密封面。 */
sealed interface HistoryAction {
    data object Load : HistoryAction()
    data class Select(val index: Int?) : HistoryAction()
    data object Retry : HistoryAction()
}

/** FU-246 根据地多边形适配桥（D19 几何前置件）。 */
interface HistoryGeoBridge {
    val available: Boolean
}

/** 前置件缺失时的只读默认壳。 */
internal object UnavailableHistoryGeoBridge : HistoryGeoBridge {
    override val available: Boolean = false
}

/** 宿主对外登记的副作用。 */
sealed interface HistorySideEffect {
    data class EntrySelected(val index: Int) : HistorySideEffect()
    data object RetryRequested : HistorySideEffect()
}

/**
 * 状态持有与副作用登记方。
 *
 * 出处过滤口径：`source` 为 null 或全空白的条目不进 [HistoryState.entries]，
 * 只计入 [HistoryState.missingSourceCount]；可见列表不含缺出处条目。
 */
class HistoryTimelineStore(
    private val bridge: HistoryGeoBridge = UnavailableHistoryGeoBridge,
) {
    var state: HistoryState = HistoryState.EMPTY
        private set

    private var sideEffectSink: ((HistorySideEffect) -> Unit)? = null

    fun onSideEffect(sink: ((HistorySideEffect) -> Unit)?) {
        sideEffectSink = sink
    }

    fun dispatch(action: HistoryAction) {
        when (action) {
            is HistoryAction.Load -> load()
            is HistoryAction.Select -> select(action.index)
            is HistoryAction.Retry -> retry()
        }
    }

    /** 原始条目由装配侧注入；桥不可用进失败降级，保留已持有部分。 */
    fun submitEntries(raw: List<HistoryEntry>) {
        if (!bridge.available) {
            state = state.copy(
                phase = TimelinePhase.FAILURE,
                error = "前置件缺失：FU-246 根据地多边形未交付",
            )
            return
        }
        val visible = raw.filter { !it.source.isNullOrBlank() }
        val missing = raw.size - visible.size
        state = if (visible.isEmpty()) {
            state.copy(
                phase = TimelinePhase.EMPTY,
                entries = emptyList(),
                missingSourceCount = missing,
            )
        } else {
            state.copy(
                phase = TimelinePhase.READY,
                entries = visible,
                missingSourceCount = missing,
            )
        }
    }

    private fun load() {
        state = state.copy(phase = TimelinePhase.LOADING)
    }

    private fun retry() {
        state = state.copy(phase = TimelinePhase.LOADING)
        emit(HistorySideEffect.RetryRequested)
    }

    private fun select(index: Int?) {
        if (index != null && (index < 0 || index >= state.entries.size)) {
            return
        }
        state = state.copy(selected = index)
        if (index != null) {
            emit(HistorySideEffect.EntrySelected(index))
        }
    }

    private fun emit(effect: HistorySideEffect) {
        sideEffectSink?.invoke(effect)
    }
}
