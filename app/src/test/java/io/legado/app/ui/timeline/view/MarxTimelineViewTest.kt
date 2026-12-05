package io.legado.app.ui.timeline.view

import io.legado.app.ui.timeline.MarxEntry
import io.legado.app.ui.timeline.MarxState
import io.legado.app.ui.timeline.TimelinePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-242 马克思轴视觉层纯函数件单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态渲染落点、空态文案与重试、骨架态、失败态保留已解析部分 + 角标告警、
 * 选中口径、计划确定性与不可变口径。
 */
class MarxTimelineViewTest {

    private fun entry(event: String) =
        MarxEntry(dateText = "1848", year = 1848, place = null, event = event, source = "史料", quote = null)

    private fun state(
        phase: TimelinePhase,
        entries: List<MarxEntry> = emptyList(),
        selected: Int? = null,
        warnings: List<String> = emptyList(),
        error: String? = null,
    ) = MarxState(phase = phase, entries = entries, selected = selected, warnings = warnings, error = error)

    @Test
    fun `1 无数据态 空态文案为数据未就绪 重试可见 骨架隐藏 可见列表为空`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertEquals(MarxTimelineVisualPlan.EMPTY_HINT, plan.emptyHint)
        assertTrue(plan.showRetry)
        assertTrue(!plan.showSkeleton)
        assertTrue(plan.visibleEntries.isEmpty())
    }

    @Test
    fun `2 加载态 骨架可见 重试隐藏`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.LOADING))

        assertTrue(plan.showSkeleton)
        assertTrue(!plan.showRetry)
    }

    @Test
    fun `3 就绪态 条目与选中下标透传到计划`() {
        val entries = listOf(entry("条目一"), entry("条目二"))
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries, selected = 1))

        assertEquals(2, plan.visibleEntries.size)
        assertEquals("条目二", plan.visibleEntries[1].event)
        assertEquals(1, plan.selected)
    }

    @Test
    fun `4 失败态 保留已解析部分 角标告警可见`() {
        val entries = listOf(entry("保留条目"))
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.FAILURE, entries = entries, error = "解析中断"))

        assertEquals(1, plan.retainedEntries.size)
        assertTrue(plan.warningBadgeVisible)
    }

    @Test
    fun `5 失败态 告警文案取错误信息`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.FAILURE, error = "甲件缺失：MarxTable 未交付"))

        assertEquals("甲件缺失：MarxTable 未交付", plan.warningText)
    }

    @Test
    fun `6 选中为 null 时计划原样透传 null`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.READY, selected = null))

        assertNull(plan.selected)
    }

    @Test
    fun `7 就绪态解析告警非空 角标告警可见`() {
        val plan = MarxTimelineVisualPlan.plan(
            state(TimelinePhase.READY, warnings = listOf("第 3 行缺列")),
        )

        assertTrue(plan.warningBadgeVisible)
        assertEquals("第 3 行缺列", plan.warningText)
    }

    @Test
    fun `8 失败态 重试入口可见`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.FAILURE, error = "解析失败"))

        assertTrue(plan.showRetry)
    }

    @Test
    fun `9 就绪态 骨架隐藏`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = listOf(entry("x"))))

        assertTrue(!plan.showSkeleton)
    }

    @Test
    fun `10 可见条目列表与状态条目逐字段相等 不可变`() {
        val entries = listOf(entry("条目甲"), entry("条目乙"))
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries))

        assertEquals(plan.visibleEntries, entries)
        assertEquals(2, plan.visibleEntries.size)
    }

    @Test
    fun `11 空态 不渲染骨架`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertTrue(!plan.showSkeleton)
    }

    @Test
    fun `12 失败态无保留条目 角标仍可见 不抛穿透`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.FAILURE, error = "解析失败"))

        assertTrue(plan.warningBadgeVisible)
        assertTrue(plan.retainedEntries.isEmpty())
    }

    @Test
    fun `13 同状态两次推导计划结果相等 确定性`() {
        val source = state(TimelinePhase.READY, entries = listOf(entry("确定性")), selected = 0)

        assertEquals(MarxTimelineVisualPlan.plan(source), MarxTimelineVisualPlan.plan(source))
    }

    @Test
    fun `14 错误与告警皆空 告警文案回落解析告警`() {
        val plan = MarxTimelineVisualPlan.plan(state(TimelinePhase.FAILURE))

        assertEquals("解析告警", plan.warningText)
    }

    @Test
    fun `15 就绪态选中条目下标保持不变`() {
        val plan = MarxTimelineVisualPlan.plan(
            state(TimelinePhase.READY, entries = listOf(entry("a"), entry("b")), selected = 0),
        )

        assertEquals(0, plan.selected)
    }
}
