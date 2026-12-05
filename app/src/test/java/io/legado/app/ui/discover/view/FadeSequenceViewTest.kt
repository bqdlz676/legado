package io.legado.app.ui.discover.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-251 [FadeSequenceVisualPlan] 单测：占位与淡入时序，消费 [FadeSequence.fadePlan]，
 * 长度、错峰递增、cap 钳制、确定性、禁无限延迟。断言均给具体期望值。
 */
class FadeSequenceViewTest {

    @Test
    fun `count 0 返回空方案`() {
        val plan = FadeSequenceVisualPlan.plan(0)
        assertTrue(plan.slots.isEmpty())
        assertEquals(0L, plan.totalDelayMs)
    }

    @Test
    fun `count 负数返回空方案`() {
        val plan = FadeSequenceVisualPlan.plan(-7)
        assertTrue(plan.slots.isEmpty())
        assertTrue(FadeSequenceVisualPlan.delays(-3).isEmpty())
    }

    @Test
    fun `槽位数等于合法 count`() {
        assertEquals(5, FadeSequenceVisualPlan.plan(5).slots.size)
        assertEquals(1, FadeSequenceVisualPlan.plan(1).slots.size)
        assertEquals(5, FadeSequenceVisualPlan.slotCount(5))
    }

    @Test
    fun `默认首项延迟为基准 40ms`() {
        assertEquals(40L, FadeSequenceVisualPlan.firstDelay(FadeSequenceVisualPlan.plan(3)))
    }

    @Test
    fun `默认 count 3 计划为 40 80 120`() {
        val plan = FadeSequenceVisualPlan.plan(3)
        assertEquals(listOf(40L, 80L, 120L), plan.slots.map { it.delayMs })
    }

    @Test
    fun `所有延迟非负`() {
        assertTrue(FadeSequenceVisualPlan.plan(12).nonNegative)
    }

    @Test
    fun `延迟单调不递减`() {
        assertTrue(FadeSequenceVisualPlan.plan(9, baseDelayMs = 30, capMs = 300).monotonic)
    }

    @Test
    fun `任一项不超过 cap 400ms`() {
        val plan = FadeSequenceVisualPlan.plan(20)
        assertTrue(plan.withinCap)
        plan.slots.forEach { assertTrue(it.delayMs <= 400L) }
    }

    @Test
    fun `总时长即末项 受 cap 钳制`() {
        val plan = FadeSequenceVisualPlan.plan(50, baseDelayMs = 40, capMs = 400)
        assertTrue(plan.totalDelayMs <= 400L)
    }

    @Test
    fun `cap 小于基准时全表钳到 cap`() {
        val plan = FadeSequenceVisualPlan.plan(4, baseDelayMs = 100, capMs = 60)
        assertEquals(listOf(60L, 60L, 60L, 60L), plan.slots.map { it.delayMs })
        assertTrue(FadeSequenceVisualPlan.hitCap(plan))
    }

    @Test
    fun `基准为 0 时全表为 0`() {
        assertEquals(listOf(0L, 0L, 0L), FadeSequenceVisualPlan.delays(3, baseDelayMs = 0))
    }

    @Test
    fun `超大 count 每项仍受 cap 约束 无无限延迟`() {
        val plan = FadeSequenceVisualPlan.plan(100, baseDelayMs = 40, capMs = 400)
        assertEquals(100, plan.slots.size)
        assertTrue(plan.withinCap)
        plan.slots.forEach { assertTrue(it.delayMs in 0L..400L) }
    }

    @Test
    fun `自定义 base 100 cap 250 count 4 逐级钳制`() {
        assertEquals(
            listOf(100L, 200L, 250L, 250L),
            FadeSequenceVisualPlan.delays(4, baseDelayMs = 100, capMs = 250),
        )
    }

    @Test
    fun `同输入两次调用逐元素相等 纯函数确定性`() {
        assertEquals(FadeSequenceVisualPlan.plan(8, 30, 200), FadeSequenceVisualPlan.plan(8, 30, 200))
    }

    @Test
    fun `cap 非正全表为 0 base 负数按 0 兜底`() {
        assertEquals(listOf(0L, 0L, 0L), FadeSequenceVisualPlan.delays(3, capMs = 0))
        assertEquals(listOf(0L, 0L), FadeSequenceVisualPlan.delays(2, capMs = -10))
        assertEquals(listOf(0L, 0L), FadeSequenceVisualPlan.delays(2, baseDelayMs = -5))
        assertFalse(FadeSequenceVisualPlan.hitCap(FadeSequenceVisualPlan.plan(3, capMs = 0)))
    }
}
