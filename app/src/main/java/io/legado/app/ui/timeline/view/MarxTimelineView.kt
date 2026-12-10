package io.legado.app.ui.timeline.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.timeline.MarxEntry
import io.legado.app.ui.timeline.MarxState
import io.legado.app.ui.timeline.TimelinePhase

/**
 * FU-242 马克思轴视觉层（乙-4 马克思轴，挂载 D18）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-242。
 * 宿主契约：`MarxState(entries, selected)`；三态落点：
 *  - 无数据 →「数据未就绪」卡片 + 重试入口；
 *  - 加载 → 轴骨架；
 *  - 失败 → 保留已解析部分 + 角标告警。
 *
 * 边界：本层只消费不可变状态快照与纯函数 [MarxTimelineVisualPlan]；不持 Store、
 * 不 startActivity、不读 assets；选中 / 重试副作用经回调上抛装配层。
 */

/**
 * 渲染决策快照：由 [MarxTimelineVisualPlan.plan] 从宿主状态纯函数推导，Composable 只读，
 * 不在视图层做状态迁移或数据解析。
 */
data class MarxTimelineVisualPlan(
    val phase: TimelinePhase,
    val emptyHint: String,
    val showRetry: Boolean,
    val showSkeleton: Boolean,
    val visibleEntries: List<MarxEntry>,
    val retainedEntries: List<MarxEntry>,
    val selected: Int?,
    val warningBadgeVisible: Boolean,
    val warningText: String?,
) {
    companion object {
        /** 无数据态固定空态文案（对齐宿主 `MarxState.emptyHint`）。 */
        const val EMPTY_HINT: String = "数据未就绪"

        /** 纯函数：宿主状态 → 渲染决策；不做 IO、不改写入参。 */
        fun plan(state: MarxState): MarxTimelineVisualPlan {
            val warningBadge = state.phase == TimelinePhase.FAILURE || state.warnings.isNotEmpty()
            val rawWarningText = state.error ?: state.warnings.firstOrNull()
            // 角标可见但既无错误也无告警条目时，回落固定文案「解析告警」，不抛 null。
            val warningText = if (warningBadge && rawWarningText == null) "解析告警" else rawWarningText
            return MarxTimelineVisualPlan(
                phase = state.phase,
                emptyHint = EMPTY_HINT,
                showRetry = state.phase == TimelinePhase.EMPTY || state.phase == TimelinePhase.FAILURE,
                showSkeleton = state.phase == TimelinePhase.LOADING,
                visibleEntries = state.entries,
                retainedEntries = state.entries,
                selected = state.selected,
                warningBadgeVisible = warningBadge,
                warningText = warningText,
            )
        }
    }
}

/**
 * 马克思时间轴 Compose 视图。
 *
 * @param state 宿主不可变状态快照。
 * @param onRetry 空态 / 失败态重试入口回调；本层不自行触发装载。
 * @param onSelect 条目选中回调；传 null 表示取消选中。
 */
@Composable
fun MarxTimelineView(
    state: MarxState,
    onRetry: () -> Unit = {},
    onSelect: (Int?) -> Unit = {},
) {
    val plan = MarxTimelineVisualPlan.plan(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        when (plan.phase) {
            TimelinePhase.EMPTY -> BasicText(text = plan.emptyHint)
            TimelinePhase.LOADING -> BasicText(text = "轴骨架")
            TimelinePhase.READY -> plan.visibleEntries.forEach { entry ->
                BasicText(text = "${entry.dateText}｜${entry.event}")
            }
            TimelinePhase.FAILURE -> plan.retainedEntries.forEach { entry ->
                BasicText(text = "${entry.dateText}｜${entry.event}")
            }
        }
        if (plan.warningBadgeVisible) {
            BasicText(text = plan.warningText ?: "解析告警")
        }
        if (plan.showRetry) {
            BasicText(text = "重试", modifier = Modifier.fillMaxWidth())
        }
    }
}
