package io.legado.app.ui.timeline

/**
 * FU-247 长征 17 段展示宿主（乙-5 党史轴，挂载 D19）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-247。
 * 契约：依赖 FU-246；`MarchState(segments, active)`；段间不连续时画虚线并标注
 * “史料缺口”，禁自行连线成假装连续。
 *
 * 依赖现状（2026-12-05 工作树核查）：FU-246 根据地多边形 `core/.../campaign/GeoPolygon.kt`
 * 零命中，属【前置件缺失】；本件留只读适配壳，不造行军段数据。
 *
 * 边界：Store 不持 View、不 startActivity；状态不可变；副作用登记回调。
 */

/** 单段行军；[continuousWithPrevious] 表示与上一段是否史料连续。 */
data class MarchSegment(
    val id: String,
    val label: String,
    val fromLat: Double?,
    val fromLon: Double?,
    val toLat: Double?,
    val toLon: Double?,
    val continuousWithPrevious: Boolean,
)

/** 段间缺口：落在上一段之后，虚线 + “史料缺口”标注。 */
data class MarchGap(
    val afterSegmentId: String,
    val label: String = GAP_LABEL,
) {
    companion object {
        const val GAP_LABEL: String = "史料缺口"
    }
}

/** 不可变宿主状态。 */
data class MarchState(
    val phase: TimelinePhase,
    val segments: List<MarchSegment>,
    val active: Int,
    val gaps: List<MarchGap>,
    val error: String?,
) {
    /**
     * 禁自行连线：缺口段之间不允许输出“合成连续连线”标记。
     * 恒为 false；视觉侧不得据此补实线。
     */
    val synthesizedContinuousLink: Boolean = false

    companion object {
        val EMPTY: MarchState = MarchState(
            phase = TimelinePhase.EMPTY,
            segments = emptyList(),
            active = -1,
            gaps = emptyList(),
            error = null,
        )
    }
}

/** 宿主动作密封面。 */
sealed interface MarchAction {
    data object Load : MarchAction()
    data class Activate(val index: Int) : MarchAction()
    data object Retry : MarchAction()
}

/** FU-246 根据地多边形适配桥（D19 几何前置件）。 */
interface MarchGeoBridge {
    val available: Boolean
}

/** 前置件缺失时的只读默认壳。 */
internal object UnavailableMarchGeoBridge : MarchGeoBridge {
    override val available: Boolean = false
}

/** 宿主对外登记的副作用。 */
sealed interface MarchSideEffect {
    data class SegmentActivated(val index: Int) : MarchSideEffect()
    data object RetryRequested : MarchSideEffect()
}

/**
 * 状态持有与副作用登记方。
 *
 * 缺口口径：第 i 段（i≥1）[MarchSegment.continuousWithPrevious] 为 false 时，
 * 在第 i-1 段之后登记一条 [MarchGap]；连续段之间不生成缺口。
 * Store 不合成任何跨缺口的连续连线。
 */
class LongMarchStore(
    private val bridge: MarchGeoBridge = UnavailableMarchGeoBridge,
) {
    var state: MarchState = MarchState.EMPTY
        private set

    private var sideEffectSink: ((MarchSideEffect) -> Unit)? = null

    fun onSideEffect(sink: ((MarchSideEffect) -> Unit)?) {
        sideEffectSink = sink
    }

    fun dispatch(action: MarchAction) {
        when (action) {
            is MarchAction.Load -> load()
            is MarchAction.Activate -> activate(action.index)
            is MarchAction.Retry -> retry()
        }
    }

    /** 行军段由装配侧注入；桥不可用进失败降级，保留已持有段列表。 */
    fun submitSegments(segments: List<MarchSegment>) {
        if (!bridge.available) {
            state = state.copy(
                phase = TimelinePhase.FAILURE,
                error = "前置件缺失：FU-246 根据地多边形未交付",
            )
            return
        }
        val gaps = buildGaps(segments)
        state = if (segments.isEmpty()) {
            state.copy(
                phase = TimelinePhase.EMPTY,
                segments = emptyList(),
                gaps = emptyList(),
            )
        } else {
            state.copy(
                phase = TimelinePhase.READY,
                segments = segments,
                gaps = gaps,
            )
        }
    }

    private fun buildGaps(segments: List<MarchSegment>): List<MarchGap> {
        if (segments.size <= 1) return emptyList()
        val gaps = ArrayList<MarchGap>()
        for (i in 1 until segments.size) {
            if (!segments[i].continuousWithPrevious) {
                gaps.add(MarchGap(afterSegmentId = segments[i - 1].id))
            }
        }
        return gaps
    }

    private fun load() {
        state = state.copy(phase = TimelinePhase.LOADING)
    }

    private fun retry() {
        state = state.copy(phase = TimelinePhase.LOADING)
        emit(MarchSideEffect.RetryRequested)
    }

    private fun activate(index: Int) {
        if (index < 0 || index >= state.segments.size) {
            return
        }
        state = state.copy(active = index)
        emit(MarchSideEffect.SegmentActivated(index))
    }

    private fun emit(effect: MarchSideEffect) {
        sideEffectSink?.invoke(effect)
    }
}
