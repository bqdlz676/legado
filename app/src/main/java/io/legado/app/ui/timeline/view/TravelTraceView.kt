package io.legado.app.ui.timeline.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.timeline.TimelinePhase
import io.legado.app.ui.timeline.TracePoint
import io.legado.app.ui.timeline.TraceState

/**
 * FU-244 全球行迹视觉层（乙-4 马克思轴，挂载 D18）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-244。
 * 宿主契约：`TraceState(points, playing, progress, skippedNoCoordinate)`；
 * 无坐标条目已在宿主侧跳过，视图末端汇总「N 条无坐标」；播放态与进度透传到画面。
 *
 * 边界：本层不做坐标投影、不造点位；地球仪投影接缝归 FU-233 前置件，本层只读快照。
 */

/**
 * 行迹渲染决策快照：由 [TravelTraceVisualPlan.plan] 纯函数推导。
 *
 * @property visiblePoints 可上屏点位（宿主已剔除无坐标条目）。
 * @property skippedCount 被跳过的无坐标条目数。
 * @property skippedSummary 末端汇总文案；0 条时为空串。
 * @property progress 播放进度，钳制在 [0,1]。
 */
data class TravelTraceVisualPlan(
    val phase: TimelinePhase,
    val visiblePoints: List<TracePoint>,
    val skippedCount: Int,
    val skippedSummary: String,
    val playing: Boolean,
    val progress: Float,
    val showRetry: Boolean,
    val showSkeleton: Boolean,
    val emptyHint: String,
    val errorText: String?,
) {
    companion object {
        /** 无数据态固定空态文案。 */
        const val EMPTY_HINT: String = "数据未就绪"

        /** 纯函数：宿主状态 → 渲染决策；进度越界在此钳制，不改写入参。 */
        fun plan(state: TraceState): TravelTraceVisualPlan {
            return TravelTraceVisualPlan(
                phase = state.phase,
                visiblePoints = state.points,
                skippedCount = state.skippedNoCoordinate,
                skippedSummary = state.skippedSummary,
                playing = state.playing,
                progress = state.progress.coerceIn(0f, 1f),
                showRetry = state.phase == TimelinePhase.EMPTY || state.phase == TimelinePhase.FAILURE,
                showSkeleton = state.phase == TimelinePhase.LOADING,
                emptyHint = EMPTY_HINT,
                errorText = state.error,
            )
        }
    }
}

/**
 * 全球行迹 Compose 视图：点位序列 + 播放态 + 进度条文案，末端附无坐标汇总。
 *
 * @param state 宿主不可变状态快照。
 * @param onRetry 空态 / 失败态重试入口回调。
 */
@Composable
fun TravelTraceView(
    state: TraceState,
    onRetry: () -> Unit = {},
) {
    val plan = TravelTraceVisualPlan.plan(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        when (plan.phase) {
            TimelinePhase.EMPTY -> BasicText(text = plan.emptyHint)
            TimelinePhase.LOADING -> BasicText(text = "行迹骨架")
            TimelinePhase.READY -> plan.visiblePoints.forEach { point ->
                BasicText(text = "${point.year ?: "—"}｜${point.label}")
            }
            TimelinePhase.FAILURE -> plan.visiblePoints.forEach { point ->
                BasicText(text = "${point.year ?: "—"}｜${point.label}")
            }
        }
        BasicText(text = if (plan.playing) "播放中" else "已暂停")
        BasicText(text = "进度 ${(plan.progress * 100).toInt()}%")
        if (plan.skippedSummary.isNotEmpty()) {
            BasicText(text = plan.skippedSummary)
        }
        if (plan.showRetry) {
            BasicText(text = "重试", modifier = Modifier.fillMaxWidth())
        }
    }
}
