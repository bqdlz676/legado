package io.legado.app.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动效降级档判定换算器单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：三档主路径换算；中低档系数再压缩；中英文档位别名与大小写不敏感；六类拒绝分支
 * （缺失 / 未知 / 基准非正 / 系数越界 / 超上限 / 零时长非低）；端点系数；确定性；直落终态标记。
 * 断言全部针对真实结论数值与分支类型，不写恒真断言，不跑编译（禁本地编译，跑留 C 段）。
 */
class MotionTierGateCalculatorTest {

    private fun evaluate(base: Long, label: String?, coefficient: Float = 1.0f): MotionTierGateResult =
        MotionTierGateCalculator.evaluate(MotionTierGateRequest(baseDurationMillis = base, tierLabel = label, coefficient = coefficient))

    private fun accepted(result: MotionTierGateResult): MotionTierGateResult.Accepted =
        result as MotionTierGateResult.Accepted

    // —— 主路径：三档换算 ——

    @Test
    fun `high tier keeps full base duration`() {
        val r = accepted(evaluate(250L, "HIGH"))
        assertEquals(MotionGateTier.HIGH, r.tier)
        assertEquals(250L, r.convertedDurationMillis)
        assertFalse("高档非零时长不直落终态", r.dropToTerminal)
    }

    @Test
    fun `mid tier compresses base to seventy percent`() {
        val r = accepted(evaluate(200L, "MID"))
        assertEquals(MotionGateTier.MID, r.tier)
        assertEquals(140L, r.convertedDurationMillis)
    }

    @Test
    fun `low tier degrades to zero instant switch`() {
        val r = accepted(evaluate(300L, "LOW"))
        assertEquals(MotionGateTier.LOW, r.tier)
        assertEquals(0L, r.convertedDurationMillis)
        assertTrue("低档直落终态", r.dropToTerminal)
    }

    @Test
    fun `mid tier further compressed by coefficient`() {
        val r = accepted(evaluate(200L, "中", 0.5f))
        assertEquals(MotionGateTier.MID, r.tier)
        assertEquals(70L, r.convertedDurationMillis)
    }

    // —— 档位别名与大小写 ——

    @Test
    fun `chinese middle label parses to mid tier`() {
        val r = accepted(evaluate(100L, "中"))
        assertEquals(MotionGateTier.MID, r.tier)
    }

    @Test
    fun `chinese low label parses to low tier`() {
        val r = accepted(evaluate(100L, "低"))
        assertEquals(MotionGateTier.LOW, r.tier)
    }

    @Test
    fun `lowercase english label parses case insensitively`() {
        val r = accepted(evaluate(100L, "high"))
        assertEquals(MotionGateTier.HIGH, r.tier)
    }

    // —— 拒绝态：档位缺失 / 未知 ——

    @Test
    fun `null tier label rejected as missing`() {
        val r = evaluate(100L, null)
        assertTrue(r is MotionTierGateResult.Rejected.TierMissing)
    }

    @Test
    fun `blank tier label rejected as missing`() {
        val r = evaluate(100L, "   ")
        assertTrue(r is MotionTierGateResult.Rejected.TierMissing)
    }

    @Test
    fun `unrecognized tier label rejected as unknown and keeps raw label`() {
        val r = evaluate(100L, "SUPER")
        assertTrue(r is MotionTierGateResult.Rejected.UnknownTier)
        assertEquals("SUPER", (r as MotionTierGateResult.Rejected.UnknownTier).rawLabel)
    }

    // —— 拒绝态：基准时长非正 ——

    @Test
    fun `zero base duration rejected as non positive`() {
        val r = evaluate(0L, "HIGH")
        assertTrue(r is MotionTierGateResult.Rejected.BaseDurationNonPositive)
        assertEquals(0L, (r as MotionTierGateResult.Rejected.BaseDurationNonPositive).baseDurationMillis)
    }

    @Test
    fun `negative base duration rejected as non positive`() {
        val r = evaluate(-50L, "中")
        assertTrue(r is MotionTierGateResult.Rejected.BaseDurationNonPositive)
    }

    // —— 拒绝态：降级系数越界 ——

    @Test
    fun `negative coefficient rejected out of bounds`() {
        val r = evaluate(100L, "HIGH", -0.1f)
        assertTrue(r is MotionTierGateResult.Rejected.CoefficientOutOfBounds)
        assertEquals(-0.1f, (r as MotionTierGateResult.Rejected.CoefficientOutOfBounds).coefficient, 0.0f)
    }

    @Test
    fun `above one coefficient rejected out of bounds`() {
        val r = evaluate(100L, "HIGH", 1.2f)
        assertTrue(r is MotionTierGateResult.Rejected.CoefficientOutOfBounds)
    }

    // —— 拒绝态：超上限 / 零时长非低 ——

    @Test
    fun `converted duration over cap rejected with cap anchor`() {
        val r = evaluate(1000L, "HIGH")
        assertTrue(r is MotionTierGateResult.Rejected.DurationOverCap)
        val over = r as MotionTierGateResult.Rejected.DurationOverCap
        assertEquals(1000L, over.convertedMillis)
        assertEquals(MotionTierGateCalculator.MAX_CONVERTED_DURATION_MILLIS, over.capMillis)
    }

    @Test
    fun `zero result on high tier rejected as zero duration not low`() {
        val r = evaluate(100L, "HIGH", 0.0f)
        assertTrue(r is MotionTierGateResult.Rejected.ZeroDurationNotLow)
        assertEquals(MotionGateTier.HIGH, (r as MotionTierGateResult.Rejected.ZeroDurationNotLow).tier)
    }

    @Test
    fun `zero result on mid tier rejected as zero duration not low`() {
        val r = evaluate(100L, "MID", 0.0f)
        assertTrue(r is MotionTierGateResult.Rejected.ZeroDurationNotLow)
        assertEquals(MotionGateTier.MID, (r as MotionTierGateResult.Rejected.ZeroDurationNotLow).tier)
    }

    // —— 端点系数与确定性 ——

    @Test
    fun `low tier accepts zero coefficient and stays instant`() {
        val r = accepted(evaluate(100L, "LOW", 0.0f))
        assertEquals(0L, r.convertedDurationMillis)
        assertTrue(r.dropToTerminal)
    }

    @Test
    fun `one coefficient accepted as upper endpoint`() {
        val r = accepted(evaluate(120L, "MID", 1.0f))
        assertEquals(84L, r.convertedDurationMillis)
    }

    @Test
    fun `same input evaluates deterministically`() {
        val first = evaluate(200L, "MID", 0.5f)
        val second = evaluate(200L, "MID", 0.5f)
        assertEquals(first, second)
    }

    @Test
    fun `accepted high result carries conversion note`() {
        val r = accepted(evaluate(250L, "高"))
        assertTrue(r.notes.any { it.contains("档位因子") })
    }

    @Test
    fun `missing tier guards before base non positive`() {
        // 守卫序：缺失先于基准非正收口；基准为 0 且档位缺失仍落 TierMissing。
        val r = evaluate(0L, null)
        assertTrue(r is MotionTierGateResult.Rejected.TierMissing)
    }
}
