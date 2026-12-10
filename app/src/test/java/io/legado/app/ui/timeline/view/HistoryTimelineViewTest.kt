package io.legado.app.ui.timeline.view

import io.legado.app.ui.timeline.HistoryEntry
import io.legado.app.ui.timeline.HistoryState
import io.legado.app.ui.timeline.TimelinePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-245 党史轴视觉层纯函数件单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态渲染落点；门槛——缺出处条目**不显示**并汇总「N 条缺出处」；
 * 选中口径、失败态保留可见条目与计划确定性。
 */
class HistoryTimelineViewTest {

    private fun entry(id: String, source: String?) =
        HistoryEntry(id = id, dateText = "1921-07", event = "条目 $id", source = source)

    private fun state(
        phase: TimelinePhase,
        entries: List<HistoryEntry> = emptyList(),
        missing: Int = 0,
        selected: Int? = null,
        error: String? = null,
    ) = HistoryState(
        phase = phase,
        entries = entries,
        missingSourceCount = missing,
        selected = selected,
        error = error,
    )

    @Test
    fun `1 无数据态 可见列表为空 重试可见 骨架隐藏`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertTrue(plan.visibleEntries.isEmpty())
        assertTrue(plan.showRetry)
        assertTrue(!plan.showSkeleton)
    }

    @Test
    fun `2 加载态 骨架可见`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.LOADING))

        assertTrue(plan.showSkeleton)
    }

    @Test
    fun `3 就绪态 带出处条目透传到可见列表`() {
        val entries = listOf(entry("a", "权威党史"), entry("b", "文献选编"))
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries))

        assertEquals(2, plan.visibleEntries.size)
        assertEquals("b", plan.visibleEntries[1].id)
    }

    @Test
    fun `4 门槛 缺出处条目不进入可见列表 防御性过滤生效`() {
        val entries = listOf(entry("有出处", "党史史料"), entry("空出处", null), entry("空白出处", "   "))
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries, missing = 2))

        assertEquals(1, plan.visibleEntries.size)
        assertEquals("有出处", plan.visibleEntries[0].id)
    }

    @Test
    fun `5 门槛 缺出处汇总文案为 N 条缺出处`() {
        val plan = HistoryTimelineVisualPlan.plan(
            state(TimelinePhase.READY, entries = listOf(entry("a", "党史")), missing = 4),
        )

        assertEquals(4, plan.missingCount)
        assertEquals("4 条缺出处", plan.missingSummary)
    }

    @Test
    fun `6 门槛 缺出处条目 id 不出现在可见列表`() {
        val entries = listOf(entry("可显示", "党史"), entry("缺出处一", null), entry("缺出处二", ""))
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries, missing = 2))

        assertTrue(plan.visibleEntries.none { it.id == "缺出处一" })
        assertTrue(plan.visibleEntries.none { it.id == "缺出处二" })
    }

    @Test
    fun `7 缺出处计数原样透传`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, missing = 7))

        assertEquals(7, plan.missingCount)
    }

    @Test
    fun `8 选中下标透传到计划`() {
        val plan = HistoryTimelineVisualPlan.plan(
            state(TimelinePhase.READY, entries = listOf(entry("a", "党史")), selected = 0),
        )

        assertEquals(0, plan.selected)
    }

    @Test
    fun `9 选中为 null 时计划原样透传 null`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, selected = null))

        assertNull(plan.selected)
    }

    @Test
    fun `10 失败态 保留可见条目 重试可见`() {
        val entries = listOf(entry("保留", "党史"))
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.FAILURE, entries = entries, error = "多边形未交付"))

        assertEquals(1, plan.visibleEntries.size)
        assertTrue(plan.showRetry)
    }

    @Test
    fun `11 失败态 错误文案透传`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.FAILURE, error = "前置件缺失：FU-246"))

        assertEquals("前置件缺失：FU-246", plan.errorText)
    }

    @Test
    fun `12 缺出处为 0 汇总文案为空串`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, missing = 0))

        assertEquals("", plan.missingSummary)
    }

    @Test
    fun `13 空态 空态文案为数据未就绪`() {
        val plan = HistoryTimelineVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertEquals(HistoryTimelineVisualPlan.EMPTY_HINT, plan.emptyHint)
    }

    @Test
    fun `14 同状态两次推导计划结果相等 确定性`() {
        val source = state(TimelinePhase.READY, entries = listOf(entry("确定性", "党史")), missing = 1)

        assertEquals(HistoryTimelineVisualPlan.plan(source), HistoryTimelineVisualPlan.plan(source))
    }

    @Test
    fun `15 可见条目列表两次读取内容相等 不可变`() {
        val entries = listOf(entry("甲", "党史"), entry("乙", "党史"))
        val first = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries)).visibleEntries
        val second = HistoryTimelineVisualPlan.plan(state(TimelinePhase.READY, entries = entries)).visibleEntries

        assertEquals(first, second)
        assertEquals(2, first.size)
    }
}
