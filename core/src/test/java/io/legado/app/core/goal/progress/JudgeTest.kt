package io.legado.app.core.goal.progress

import io.legado.app.core.goal.progress.judge.JudgeAdvisor
import io.legado.app.core.goal.progress.judge.JudgeReading
import io.legado.app.core.goal.progress.judge.JudgeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JudgeAdvisor] 达成判定单测（纯 JVM，只用 org.junit；不跑编译、不接渲染层）。
 *
 * 断言回源生产件 KDoc 口径：完成度 = 已读 / 目标，超额封顶 100%；缺记录按 0 计并标
 * NOT_RECORDED，与 NOT_ACHIEVED 区分；目标 ≤0 防御兜底为 1。每条用例标注「改坏哪条规则会让它红」。
 */
class JudgeTest {

    /** 有记录输入。 */
    private fun recorded(amount: Long): JudgeReading = JudgeReading(recorded = true, amount = amount)

    /** 正例 1：足额达标，完成度 100%，未封顶。 */
    @Test
    fun `足额达标`() {
        val result = JudgeAdvisor.evaluate(recorded(60L), 60L)
        assertEquals(JudgeStatus.ACHIEVED, result.status)
        assertEquals(1.0, result.ratio, 1e-9)
        assertFalse(result.capped)
        assertEquals(60L, result.read)
    }

    /** 正例 2：超额完成，完成度封顶 100%，封顶标记置真、已读原值保留。 */
    @Test
    fun `超额封顶`() {
        val result = JudgeAdvisor.evaluate(recorded(150L), 100L)
        assertEquals(JudgeStatus.ACHIEVED, result.status)
        assertEquals(1.0, result.ratio, 1e-9)
        assertTrue(result.capped)
        assertEquals(150L, result.read)
        assertEquals(100L, result.target)
    }

    /** 正例 3：部分达成，完成度按比例折算，未封顶。 */
    @Test
    fun `部分达成`() {
        val result = JudgeAdvisor.evaluate(recorded(25L), 50L)
        assertEquals(JudgeStatus.PARTIAL, result.status)
        assertEquals(0.5, result.ratio, 1e-9)
        assertFalse(result.capped)
    }

    /** 正例 4：有记录但读了 0，判未达成，完成度 0。 */
    @Test
    fun `有记录零实绩判未达成`() {
        val result = JudgeAdvisor.evaluate(recorded(0L), 30L)
        assertEquals(JudgeStatus.NOT_ACHIEVED, result.status)
        assertEquals(0.0, result.ratio, 1e-9)
        assertEquals(0L, result.read)
    }

    /** 正例 5：缺记录按 0 计，但标「未记录」而非「未达成」。 */
    @Test
    fun `缺记录标未记录`() {
        val result = JudgeAdvisor.evaluate(JudgeReading.unrecorded(), 30L)
        assertEquals(JudgeStatus.NOT_RECORDED, result.status)
        assertNotEquals(JudgeStatus.NOT_ACHIEVED, result.status)
        assertEquals(0L, result.read)
        assertEquals(0.0, result.ratio, 1e-9)
        assertFalse(result.capped)
    }

    /** 正例 6：目标 ≤0 防御兜底为 1，不抛除零、不返回负目标。 */
    @Test
    fun `非正目标防御兜底`() {
        val zeroTarget = JudgeAdvisor.evaluate(recorded(5L), 0L)
        assertEquals(1L, zeroTarget.target)
        val negTarget = JudgeAdvisor.evaluate(recorded(5L), -3L)
        assertEquals(1L, negTarget.target)
        assertTrue(negTarget.ratio <= 1.0)
    }

    /** 正例 7：未记录输入工厂恒为 recorded=false、amount=0。 */
    @Test
    fun `未记录工厂基线`() {
        val unrecorded = JudgeReading.unrecorded()
        assertFalse(unrecorded.recorded)
        assertEquals(0L, unrecorded.amount)
    }
}
