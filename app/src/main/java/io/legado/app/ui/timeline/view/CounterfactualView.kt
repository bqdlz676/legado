package io.legado.app.ui.timeline.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.timeline.CounterfactualBranch
import io.legado.app.ui.timeline.CounterfactualState
import io.legado.app.ui.timeline.TimelinePhase

/**
 * FU-248 四渡赤水反事实推演视觉层（乙-5 党史轴，挂载 D19）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-248。
 * 门槛：
 *  - 界面固定标注「这是推演不是史实」，空 / 加载 / 就绪 / 失败四态均可见；
 *  - 每个分支给依据与置信度；
 *  - 无依据（或置信度越界）分支置灰、不可点。
 *
 * 边界：本层不推进回合、不下推演结论；回合推导接缝归 FU-226 前置件。
 */

/**
 * 单分支渲染项。
 *
 * @property rationale 分支依据；null / 空白表示无依据。
 * @property confidence 置信度（0..1）。
 * @property enabled 可点条件，对齐宿主 [CounterfactualBranch.enabled]。
 * @property greyed 置灰展示；不可点分支恒置灰。
 * @property clickable 是否响应点击；不可点分支恒不可点。
 */
data class CounterfactualBranchView(
    val id: String,
    val title: String,
    val rationale: String?,
    val confidence: Double,
    val enabled: Boolean,
    val greyed: Boolean,
    val clickable: Boolean,
)

/**
 * 推演面板渲染决策快照：由 [CounterfactualVisualPlan.plan] 纯函数推导。
 *
 * @property disclaimer 固定免责标注；任何阶段都必须随画面带出。
 * @property disclaimerVisible 免责标注可见性；恒为 true。
 */
data class CounterfactualVisualPlan(
    val phase: TimelinePhase,
    val branches: List<CounterfactualBranchView>,
    val disclaimer: String,
    val disclaimerVisible: Boolean,
    val selected: String?,
    val showRetry: Boolean,
    val errorText: String?,
) {
    companion object {
        /** 纯函数：宿主状态 → 渲染决策；无依据分支置灰且不可点，不改写入参。 */
        fun plan(state: CounterfactualState): CounterfactualVisualPlan {
            val views = state.branches.map { branch ->
                CounterfactualBranchView(
                    id = branch.id,
                    title = branch.title,
                    rationale = branch.rationale,
                    confidence = branch.confidence,
                    enabled = branch.enabled,
                    greyed = !branch.enabled,
                    clickable = branch.enabled,
                )
            }
            return CounterfactualVisualPlan(
                phase = state.phase,
                branches = views,
                disclaimer = state.disclaimer.ifBlank { CounterfactualState.DISCLAIMER },
                disclaimerVisible = true,
                selected = state.selected,
                showRetry = state.phase == TimelinePhase.EMPTY || state.phase == TimelinePhase.FAILURE,
                errorText = state.error,
            )
        }
    }
}

/**
 * 反事实推演 Compose 视图：固定免责标注置顶，分支列依据 + 置信度，置灰分支不可点。
 *
 * @param state 宿主不可变状态快照。
 * @param onRetry 空态 / 失败态重试入口回调。
 * @param onSelect 分支选中回调；不可点分支由宿主拒收。
 */
@Composable
fun CounterfactualView(
    state: CounterfactualState,
    onRetry: () -> Unit = {},
    onSelect: (String) -> Unit = {},
) {
    val plan = CounterfactualVisualPlan.plan(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        if (plan.disclaimerVisible) {
            BasicText(text = plan.disclaimer)
        }
        when (plan.phase) {
            TimelinePhase.EMPTY -> BasicText(text = "数据未就绪")
            TimelinePhase.LOADING -> BasicText(text = "推演骨架")
            TimelinePhase.READY -> plan.branches.forEach { branch ->
                BasicText(text = "${branch.title}｜依据：${branch.rationale ?: "无"}｜置信度：${branch.confidence}")
            }
            TimelinePhase.FAILURE -> plan.branches.forEach { branch ->
                BasicText(text = "${branch.title}｜依据：${branch.rationale ?: "无"}｜置信度：${branch.confidence}")
            }
        }
        if (plan.showRetry) {
            BasicText(text = "重试", modifier = Modifier.fillMaxWidth())
        }
    }
}
