package io.legado.app.core.typescale.fit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号适配求解层单测（纯 JVM，只用 org.junit）。
 * 覆盖：预算核算与非法分支、按宽×字数反解、上下限钳制与配置写反交换、可行 / 兜底最小档 / 非法裁决。
 * 浮点比较带 1e-6f 容差；本层不读系统度量，无 px/sp 换算。
 */
class FitTypescaleTest {

    // —— FitBudget 预算核算 ——

    @Test
    fun `plan valid after padding deduction`() {
        val plan = FitBudget.plan(360f, 16f, 16f, 20)
        assertTrue(plan.valid)
        assertEquals(328f, plan.usableWidth, 1e-6f)
        assertEquals(20, plan.charsPerLine)
        assertEquals("", plan.reason)
    }

    @Test
    fun `plan rejects non positive screen width`() {
        val plan = FitBudget.plan(0f, 0f, 0f, 20)
        assertFalse(plan.valid)
        assertEquals(FitPlan.REASON_NO_WIDTH, plan.reason)
        assertEquals(0f, plan.usableWidth, 1e-6f)
    }

    @Test
    fun `plan rejects padding wider than screen`() {
        val plan = FitBudget.plan(20f, 16f, 16f, 20)
        assertFalse(plan.valid)
        assertEquals(FitPlan.REASON_PADDING, plan.reason)
    }

    @Test
    fun `plan rejects non positive chars per line`() {
        val plan = FitBudget.plan(360f, 16f, 16f, 0)
        assertFalse(plan.valid)
        assertEquals(FitPlan.REASON_NO_CHARS, plan.reason)
    }

    @Test
    fun `usable width clamps negative remainder to zero`() {
        val w = FitBudget.usableWidth(30f, 20f, 20f)
        assertEquals(0f, w, 1e-6f)
    }

    // —— FitSolve 反解 ——

    @Test
    fun `solve han advance derives size from width and chars`() {
        // 328 / 20 = 16.4
        val size = FitSolve.solve(328f, 20)
        assertEquals(16.4f, size, 1e-6f)
    }

    @Test
    fun `solve honors narrower char advance`() {
        // 西文系数 0.5：328 / (20*0.5) = 32.8
        val size = FitSolve.solve(328f, 20, 0.5f)
        assertEquals(32.8f, size, 1e-6f)
    }

    @Test
    fun `solve returns zero on illegal inputs`() {
        assertEquals(0f, FitSolve.solve(0f, 20), 1e-6f)
        assertEquals(0f, FitSolve.solve(328f, 0), 1e-6f)
        assertEquals(0f, FitSolve.solve(328f, 20, 0f), 1e-6f)
    }

    // —— FitClamp 上下限钳制 ——

    @Test
    fun `clamp keeps in range value`() {
        val r = FitClamp.clamp(16f, 12f, 24f)
        assertEquals(16f, r.size, 1e-6f)
        assertFalse(r.clippedLow)
        assertFalse(r.clippedHigh)
        assertFalse(r.swapped)
    }

    @Test
    fun `clamp lifts below minimum`() {
        val r = FitClamp.clamp(8f, 12f, 24f)
        assertTrue(r.clippedLow)
        assertFalse(r.clippedHigh)
        assertEquals(12f, r.size, 1e-6f)
    }

    @Test
    fun `clamp presses above maximum`() {
        val r = FitClamp.clamp(30f, 12f, 24f)
        assertTrue(r.clippedHigh)
        assertFalse(r.clippedLow)
        assertEquals(24f, r.size, 1e-6f)
    }

    @Test
    fun `clamp swaps reversed bounds and marks swapped`() {
        val r = FitClamp.clamp(16f, 24f, 12f) // 上下限写反
        assertTrue(r.swapped)
        assertEquals(16f, r.size, 1e-6f)
    }

    // —— FitVerdict 裁决 ——

    @Test
    fun `verdict feasible when solved in range`() {
        val v = FitVerdictDecide.decide(16.4f, 12f, 24f, 12f)
        assertTrue(v is FitVerdict.Feasible)
        assertEquals(16.4f, (v as FitVerdict.Feasible).size, 1e-6f)
    }

    @Test
    fun `verdict fallback min when solved below minimum`() {
        val v = FitVerdictDecide.decide(9f, 12f, 24f, 12f)
        assertTrue(v is FitVerdict.FallbackMin)
        assertEquals(12f, (v as FitVerdict.FallbackMin).minSize, 1e-6f)
        assertEquals(FitVerdict.REASON_NO_SOLUTION, v.reason)
    }

    @Test
    fun `verdict invalid when solved non positive`() {
        val v = FitVerdictDecide.decide(0f, 12f, 24f, 12f)
        assertTrue(v is FitVerdict.Invalid)
        assertEquals(FitVerdict.REASON_BAD_INPUT, (v as FitVerdict.Invalid).reason)
    }

    @Test
    fun `verdict caps solved at maximum`() {
        val v = FitVerdictDecide.decide(30f, 12f, 24f, 12f)
        assertTrue(v is FitVerdict.Feasible)
        assertEquals(24f, (v as FitVerdict.Feasible).size, 1e-6f)
    }
}
