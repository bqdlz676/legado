package io.legado.app.ui.timeline

/**
 * FU-244 全球行迹宿主（乙-4 马克思轴，挂载 D18）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-244。
 * 契约：依赖 FU-233（3D 地球视图）；`TraceState(points, playing, progress)`；
 * 坐标为空的条目跳过并在末端汇总“N 条无坐标”。
 *
 * 依赖现状（2026-12-05 工作树核查）：FU-233 归档件 `ui/map/globe/host/GlobeHostController`
 * 为战役回放地球仪，未暴露行迹投影接缝；按规格留只读适配壳，报告标注【前置件接缝未补】。
 * 本件不造行迹点位数据。
 *
 * 边界：Store 不持 View、不 startActivity；状态不可变；副作用登记回调。
 */

/** 单条行迹点；lat/lon 为 null 表示无坐标，装载时跳过并计入汇总。 */
data class TracePoint(
    val label: String,
    val lat: Double?,
    val lon: Double?,
    val year: Int?,
)

/** 不可变宿主状态。 */
data class TraceState(
    val phase: TimelinePhase,
    val points: List<TracePoint>,
    val skippedNoCoordinate: Int,
    val playing: Boolean,
    val progress: Float,
    val error: String?,
) {
    /** 末端汇总文案：无坐标条目数为 0 时给空串，否则 “N 条无坐标”。 */
    val skippedSummary: String
        get() = if (skippedNoCoordinate == 0) "" else "${skippedNoCoordinate} 条无坐标"

    companion object {
        val EMPTY: TraceState = TraceState(
            phase = TimelinePhase.EMPTY,
            points = emptyList(),
            skippedNoCoordinate = 0,
            playing = false,
            progress = 0f,
            error = null,
        )
    }
}

/** 宿主动作密封面。 */
sealed interface TraceAction {
    /** 装载原始点位列表。 */
    data class Load(val raw: List<TracePoint>) : TraceAction()

    data object Play : TraceAction()
    data object Pause : TraceAction()

    /** 进度拖动；取值在 Store 内钳制到 [0,1]。 */
    data class Seek(val progress: Float) : TraceAction()

    data object Retry : TraceAction()
}

/** FU-233 地球视图行迹投影适配桥。 */
interface GlobeTraceBridge {
    val available: Boolean
}

/** 前置件接缝未补时的只读默认壳。 */
internal object UnavailableGlobeTraceBridge : GlobeTraceBridge {
    override val available: Boolean = false
}

/** 宿主对外登记的副作用。 */
sealed interface TraceSideEffect {
    data object PlayRequested : TraceSideEffect()
    data object PauseRequested : TraceSideEffect()
}

/**
 * 状态持有与副作用登记方。
 *
 * - 无坐标条目不进 [TraceState.points]，只计入 [TraceState.skippedNoCoordinate]；
 * - 进度钳制 [0,1]；桥不可用进失败降级，保留已有点位。
 */
class TravelTraceStore(
    private val bridge: GlobeTraceBridge = UnavailableGlobeTraceBridge,
) {
    var state: TraceState = TraceState.EMPTY
        private set

    private var sideEffectSink: ((TraceSideEffect) -> Unit)? = null

    fun onSideEffect(sink: ((TraceSideEffect) -> Unit)?) {
        sideEffectSink = sink
    }

    fun dispatch(action: TraceAction) {
        when (action) {
            is TraceAction.Load -> load(action.raw)
            is TraceAction.Play -> play()
            is TraceAction.Pause -> pause()
            is TraceAction.Seek -> seek(action.progress)
            is TraceAction.Retry -> retry()
        }
    }

    private fun load(raw: List<TracePoint>) {
        if (!bridge.available) {
            state = state.copy(
                phase = TimelinePhase.FAILURE,
                error = "前置件缺失：FU-233 3D 地球视图行迹投影接缝未补",
            )
            return
        }
        val valid = raw.filter { it.lat != null && it.lon != null }
        val skipped = raw.size - valid.size
        state = if (valid.isEmpty()) {
            state.copy(
                phase = TimelinePhase.EMPTY,
                points = emptyList(),
                skippedNoCoordinate = skipped,
            )
        } else {
            state.copy(
                phase = TimelinePhase.READY,
                points = valid,
                skippedNoCoordinate = skipped,
            )
        }
    }

    private fun play() {
        state = state.copy(playing = true)
        emit(TraceSideEffect.PlayRequested)
    }

    private fun pause() {
        state = state.copy(playing = false)
        emit(TraceSideEffect.PauseRequested)
    }

    private fun seek(progress: Float) {
        state = state.copy(progress = progress.coerceIn(0f, 1f))
    }

    private fun retry() {
        state = state.copy(phase = TimelinePhase.LOADING)
    }

    private fun emit(effect: TraceSideEffect) {
        sideEffectSink?.invoke(effect)
    }
}
