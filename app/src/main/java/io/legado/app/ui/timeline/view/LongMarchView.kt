package io.legado.app.ui.timeline.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.timeline.MarchGap
import io.legado.app.ui.timeline.MarchSegment
import io.legado.app.ui.timeline.MarchState
import io.legado.app.ui.timeline.TimelinePhase

/**
 * FU-247 长征 17 段视觉层（乙-5 党史轴，挂载 D19）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-247。
 * 宿主契约：`MarchState(segments, active, gaps)`；门槛：段间不连续时画**虚线**并
 * 标注「史料缺口」；**禁自行连线**成假装连续——缺口之间不输出合成连续实线。
 *
 * 边界：本层不补点、不插值、不跨缺口连线；几何缺口归 FU-246 前置件口径。
 */

/**
 * 段间缺口渲染项。
 *
 * @property afterSegmentId 缺口锚定的上一段 id。
 * @property label 缺口标注文案，固定「史料缺口」。
 * @property dashed 缺口连接线是否为虚线；缺口恒为虚线。
 * @property synthesizedContinuousLink 是否合成跨缺口连续实线；恒为 false（禁自行连线）。
 */
data class MarchGapPlacement(
    val afterSegmentId: String,
    val label: String,
    val dashed: Boolean,
    val synthesizedContinuousLink: Boolean,
)

/**
 * 长征段渲染决策快照：由 [LongMarchVisualPlan.plan] 纯函数推导。
 *
 * @property segments 行军段序列（17 段口径由装配层注入）。
 * @property active 当前激活段下标；-1 表示未激活。
 * @property gaps 段间缺口落点；连续段之间不生成缺口项。
 */
data class LongMarchVisualPlan(
    val phase: TimelinePhase,
    val segments: List<MarchSegment>,
    val active: Int,
    val gaps: List<MarchGapPlacement>,
    val showRetry: Boolean,
    val showSkeleton: Boolean,
    val errorText: String?,
) {
    companion object {
        /** 缺口标注固定文案（对齐宿主 [MarchGap.GAP_LABEL]）。 */
        const val GAP_LABEL: String = MarchGap.GAP_LABEL

        /** 纯函数：宿主状态 → 渲染决策；缺口恒虚线，且不产出任何跨缺口连续实线。 */
        fun plan(state: MarchState): LongMarchVisualPlan {
            val placements = state.gaps.map { gap ->
                MarchGapPlacement(
                    afterSegmentId = gap.afterSegmentId,
                    label = gap.label.ifBlank { GAP_LABEL },
                    dashed = true,
                    synthesizedContinuousLink = false,
                )
            }
            return LongMarchVisualPlan(
                phase = state.phase,
                segments = state.segments,
                active = state.active,
                gaps = placements,
                showRetry = state.phase == TimelinePhase.EMPTY || state.phase == TimelinePhase.FAILURE,
                showSkeleton = state.phase == TimelinePhase.LOADING,
                errorText = state.error,
            )
        }
    }
}

/**
 * 长征路线 Compose 视图：段序列 + 缺口虚线标注；缺口处不得补成连续实线。
 *
 * @param state 宿主不可变状态快照。
 * @param onRetry 空态 / 失败态重试入口回调。
 * @param onActivate 段激活回调。
 */
@Composable
fun LongMarchView(
    state: MarchState,
    onRetry: () -> Unit = {},
    onActivate: (Int) -> Unit = {},
) {
    val plan = LongMarchVisualPlan.plan(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        when (plan.phase) {
            TimelinePhase.EMPTY -> BasicText(text = "数据未就绪")
            TimelinePhase.LOADING -> BasicText(text = "长征路线骨架")
            TimelinePhase.READY -> plan.segments.forEach { segment ->
                BasicText(text = "${segment.label}")
            }
            TimelinePhase.FAILURE -> plan.segments.forEach { segment ->
                BasicText(text = "${segment.label}")
            }
        }
        plan.gaps.forEach { gap ->
            BasicText(text = "虚线缺口｜${gap.label}")
        }
        if (plan.showRetry) {
            BasicText(text = "重试", modifier = Modifier.fillMaxWidth())
        }
    }
}
