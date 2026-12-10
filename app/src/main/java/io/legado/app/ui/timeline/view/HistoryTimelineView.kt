package io.legado.app.ui.timeline.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.timeline.HistoryEntry
import io.legado.app.ui.timeline.HistoryState
import io.legado.app.ui.timeline.TimelinePhase

/**
 * FU-245 党史轴视觉层（乙-5 党史轴，挂载 D19）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-245。
 * 宿主契约：`HistoryState`（含出处字段）；门槛：缺出处条目**不显示**，
 * 并在末端汇总「N 条缺出处」。视图层再做一次防御性过滤，确保缺出处条目不上屏。
 *
 * 边界：本层不解析史料、不补出处；三态同 FU-242。
 */

/**
 * 党史轴渲染决策快照。
 *
 * @property visibleEntries 可上屏条目；不含出处为空 / 全空白的条目。
 * @property missingCount 缺出处条目计数（宿主侧口径）。
 * @property missingSummary 缺出处汇总文案；0 条时为空串。
 */
data class HistoryTimelineVisualPlan(
    val phase: TimelinePhase,
    val visibleEntries: List<HistoryEntry>,
    val missingCount: Int,
    val missingSummary: String,
    val selected: Int?,
    val showRetry: Boolean,
    val showSkeleton: Boolean,
    val emptyHint: String,
    val errorText: String?,
) {
    companion object {
        /** 无数据态固定空态文案。 */
        const val EMPTY_HINT: String = "数据未就绪"

        /** 纯函数：宿主状态 → 渲染决策；防御性剔除缺出处条目，不改写入参。 */
        fun plan(state: HistoryState): HistoryTimelineVisualPlan {
            val visible = state.entries.filter { !it.source.isNullOrBlank() }
            return HistoryTimelineVisualPlan(
                phase = state.phase,
                visibleEntries = visible,
                missingCount = state.missingSourceCount,
                missingSummary = state.missingSourceSummary,
                selected = state.selected,
                showRetry = state.phase == TimelinePhase.EMPTY || state.phase == TimelinePhase.FAILURE,
                showSkeleton = state.phase == TimelinePhase.LOADING,
                emptyHint = EMPTY_HINT,
                errorText = state.error,
            )
        }
    }
}

/**
 * 党史时间轴 Compose 视图：条目序列 + 缺出处汇总；缺出处条目不进入可见列表。
 *
 * @param state 宿主不可变状态快照。
 * @param onRetry 空态 / 失败态重试入口回调。
 * @param onSelect 条目选中回调；传 null 表示取消选中。
 */
@Composable
fun HistoryTimelineView(
    state: HistoryState,
    onRetry: () -> Unit = {},
    onSelect: (Int?) -> Unit = {},
) {
    val plan = HistoryTimelineVisualPlan.plan(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        when (plan.phase) {
            TimelinePhase.EMPTY -> BasicText(text = plan.emptyHint)
            TimelinePhase.LOADING -> BasicText(text = "党史轴骨架")
            TimelinePhase.READY -> plan.visibleEntries.forEach { entry ->
                BasicText(text = "${entry.dateText}｜${entry.event}")
            }
            TimelinePhase.FAILURE -> plan.visibleEntries.forEach { entry ->
                BasicText(text = "${entry.dateText}｜${entry.event}")
            }
        }
        if (plan.missingSummary.isNotEmpty()) {
            BasicText(text = plan.missingSummary)
        }
        if (plan.showRetry) {
            BasicText(text = "重试", modifier = Modifier.fillMaxWidth())
        }
    }
}
