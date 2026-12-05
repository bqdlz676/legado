package io.legado.app.ui.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-251 [FadeSequence.fadePlan] 纯函数单测：长度、错峰递增、cap 钳制、确定性、禁无限延迟。
 */
class FadeSequenceTest {

    @Test
    fun `count 0 返回空表`() {
        assertTrue(FadeSequence.fadePlan(0).isEmpty())
    }

    @Test
    fun `count 负数返回空表`() {
        assertTrue(FadeSequence.fadePlan(-7).isEmpty())
    }

    @Test
    fun `返回表长度等于 count`() {
        assertEquals(5, FadeSequence.fadePlan(5).size)
        assertEquals(1, FadeSequence.fadePlan(1).size)
    }

    @Test
    fun `默认首项延迟为基准 40ms`() {
        assertEquals(40L, FadeSequence.fadePlan(3).first())
    }

    @Test
    fun `默认 count 3 计划为 40 80 120`() {
        assertEquals(listOf(40L, 80L, 120L), FadeSequence.fadePlan(3))
    }

    @Test
    fun `所有延迟非负`() {
        FadeSequence.fadePlan(12).forEach { assertTrue(it >= 0L) }
    }

    @Test
    fun `延迟单调不递减`() {
        val plan = FadeSequence.fadePlan(9, baseDelayMs = 30, capMs = 300)
        for (i in 1 until plan.size) {
            assertTrue("第 ${i} 项不得小于前一项", plan[i] >= plan[i - 1])
        }
    }

    @Test
    fun `任一项不超过 cap 400ms`() {
        FadeSequence.fadePlan(20).forEach { assertTrue(it <= 400L) }
    }

    @Test
    fun `总时长即末项 受 cap 钳制`() {
        val plan = FadeSequence.fadePlan(50, baseDelayMs = 40, capMs = 400)
        assertTrue(plan.last() <= 400L)
    }

    @Test
    fun `cap 小于基准时全表钳到 cap`() {
        val plan = FadeSequence.fadePlan(4, baseDelayMs = 100, capMs = 60)
        assertEquals(listOf(60L, 60L, 60L, 60L), plan)
    }

    @Test
    fun `基准为 0 时全表为 0`() {
        assertEquals(listOf(0L, 0L, 0L), FadeSequence.fadePlan(3, baseDelayMs = 0))
    }

    @Test
    fun `超大 count 每项仍受 cap 约束 无无限延迟`() {
        val plan = FadeSequence.fadePlan(100, baseDelayMs = 40, capMs = 400)
        assertEquals(100, plan.size)
        plan.forEach { assertTrue(it in 0L..400L) }
    }

    @Test
    fun `自定义 base 100 cap 250 count 4 逐级钳制`() {
        assertEquals(
            listOf(100L, 200L, 250L, 250L),
            FadeSequence.fadePlan(4, baseDelayMs = 100, capMs = 250)
        )
    }

    @Test
    fun `同输入两次调用结果逐元素相等 纯函数确定性`() {
        assertEquals(FadeSequence.fadePlan(8, 30, 200), FadeSequence.fadePlan(8, 30, 200))
    }

    @Test
    fun `cap 非正时全表为 0`() {
        assertEquals(listOf(0L, 0L, 0L), FadeSequence.fadePlan(3, capMs = 0))
        assertEquals(listOf(0L, 0L), FadeSequence.fadePlan(2, capMs = -10))
    }

    @Test
    fun `base 负数按 0 兜底`() {
        assertEquals(listOf(0L, 0L), FadeSequence.fadePlan(2, baseDelayMs = -5))
    }

    @Test
    fun `单项计划返回基准值`() {
        assertEquals(listOf(40L), FadeSequence.fadePlan(1))
    }
}
