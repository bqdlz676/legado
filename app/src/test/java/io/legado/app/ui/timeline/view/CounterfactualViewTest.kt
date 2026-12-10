package io.legado.app.ui.timeline.view

import io.legado.app.ui.timeline.CounterfactualBranch
import io.legado.app.ui.timeline.CounterfactualState
import io.legado.app.ui.timeline.TimelinePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-248 四渡赤水反事实推演视觉层纯函数件单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：门槛——固定标注「这是推演不是史实」四态可见；每分支给依据与置信度；
 * 无依据 / 越界置信度分支置灰不可点；选中口径、失败态保留分支与计划确定性。
 */
class CounterfactualViewTest {

    private fun branch(id: String, rationale: String? = "史料依据", confidence: Double = 0.7) =
        CounterfactualBranch(id = id, title = "分支 $id", rationale = rationale, confidence = confidence)

    private fun state(
        phase: TimelinePhase,
        branches: List<CounterfactualBranch> = emptyList(),
        selected: String? = null,
        error: String? = null,
    ) = CounterfactualState(
        phase = phase,
        branches = branches,
        disclaimer = CounterfactualState.DISCLAIMER,
        selected = selected,
        error = error,
    )

    @Test
    fun `1 空态 免责标注可见且文案为这是推演不是史实`() {
        val plan = CounterfactualVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertTrue(plan.disclaimerVisible)
        assertEquals("这是推演不是史实", plan.disclaimer)
    }

    @Test
    fun `2 门槛 就绪态固定免责标注仍可见`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("a"))),
        )

        assertTrue(plan.disclaimerVisible)
        assertEquals(CounterfactualState.DISCLAIMER, plan.disclaimer)
    }

    @Test
    fun `3 门槛 失败态固定免责标注仍可见`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.FAILURE, branches = listOf(branch("a")), error = "回合接缝未补"),
        )

        assertTrue(plan.disclaimerVisible)
        assertEquals("这是推演不是史实", plan.disclaimer)
    }

    @Test
    fun `4 门槛 加载态固定免责标注仍可见`() {
        val plan = CounterfactualVisualPlan.plan(state(TimelinePhase.LOADING))

        assertTrue(plan.disclaimerVisible)
        assertEquals(CounterfactualState.DISCLAIMER, plan.disclaimer)
    }

    @Test
    fun `5 有依据且置信度界内 分支可点且不置灰`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("a", "依据", 0.8))),
        )

        val view = plan.branches[0]
        assertTrue(view.enabled)
        assertTrue(view.clickable)
        assertFalse(view.greyed)
    }

    @Test
    fun `6 门槛 无依据分支置灰且不可点`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("无依据", rationale = null))),
        )

        val view = plan.branches[0]
        assertFalse(view.enabled)
        assertFalse(view.clickable)
        assertTrue(view.greyed)
    }

    @Test
    fun `7 置信度越界上界 分支置灰不可点`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("超上界", confidence = 1.5))),
        )

        val view = plan.branches[0]
        assertFalse(view.enabled)
        assertTrue(view.greyed)
        assertFalse(view.clickable)
    }

    @Test
    fun `8 置信度越界下界 分支置灰不可点`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("超下界", confidence = -0.2))),
        )

        val view = plan.branches[0]
        assertFalse(view.enabled)
        assertTrue(view.greyed)
        assertFalse(view.clickable)
    }

    @Test
    fun `9 分支依据文案透传到视图项`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("a", "遵义会议决议"))),
        )

        assertEquals("遵义会议决议", plan.branches[0].rationale)
    }

    @Test
    fun `10 分支置信度数值透传`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("a", confidence = 0.66))),
        )

        assertEquals(0.66, plan.branches[0].confidence, 0.0001)
    }

    @Test
    fun `11 分支标题透传`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("标题支"))),
        )

        assertEquals("分支 标题支", plan.branches[0].title)
    }

    @Test
    fun `12 选中分支 id 透传`() {
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.READY, branches = listOf(branch("a")), selected = "a"),
        )

        assertEquals("a", plan.selected)
    }

    @Test
    fun `13 失败态保留已有分支 免责标注仍可见`() {
        val branches = listOf(branch("保留支"))
        val plan = CounterfactualVisualPlan.plan(
            state(TimelinePhase.FAILURE, branches = branches, error = "前置件缺失：FU-226"),
        )

        assertEquals(1, plan.branches.size)
        assertTrue(plan.disclaimerVisible)
    }

    @Test
    fun `14 失败态 重试入口可见`() {
        val plan = CounterfactualVisualPlan.plan(state(TimelinePhase.FAILURE, error = "回合接缝未补"))

        assertTrue(plan.showRetry)
    }

    @Test
    fun `15 同状态两次推导计划结果相等 确定性`() {
        val source = state(TimelinePhase.READY, branches = listOf(branch("确定性")), selected = "确定性")

        assertEquals(CounterfactualVisualPlan.plan(source), CounterfactualVisualPlan.plan(source))
    }
}
