package io.legado.app.core.thememaplite.derive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 明度阶派生层单测（纯 JVM，只用 org.junit）。
 * 覆盖：成表阶数、抬浅 / 压深单调、明度钳顶、非法入参落空表、WCAG 对比、
 * 不足拉修、达标不改写、用尽留痕、门面派生 / 降级、alpha 保留、确定性。
 */
class DeriveMapliteTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val lightGray = 0xFFCCCCCC.toInt()
    private val midGray = 0xFF808080.toInt()

    private fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF

    // —— RampBuilder 成表 ——

    @Test
    fun `ramp produces requested level count`() {
        val ramp = RampBuilder.ramp(midGray, levels = 3, step = 0.1, direction = StepDirection.LIGHTEN)
        assertEquals(3, ramp.size)
        assertEquals(0, ramp[0].level)
        assertEquals(2, ramp[2].level)
    }

    @Test
    fun `lighten raises lightness monotonically`() {
        val ramp = RampBuilder.ramp(midGray, levels = 3, step = 0.1, direction = StepDirection.LIGHTEN)
        assertTrue(ramp[1].lightness > ramp[0].lightness)
        assertTrue(ramp[2].lightness > ramp[1].lightness)
    }

    @Test
    fun `darken lowers lightness monotonically`() {
        val ramp = RampBuilder.ramp(midGray, levels = 3, step = 0.1, direction = StepDirection.DARKEN)
        assertTrue(ramp[1].lightness < ramp[0].lightness)
        assertTrue(ramp[2].lightness < ramp[1].lightness)
    }

    @Test
    fun `lightness clamps to white ceiling`() {
        val ramp = RampBuilder.ramp(midGray, levels = 4, step = 0.6, direction = StepDirection.LIGHTEN)
        assertTrue(ramp.last().lightness <= 1.0)
        assertEquals(1.0, ramp.last().lightness, 1e-9)
    }

    @Test
    fun `invalid levels yield empty ramp`() {
        assertTrue(RampBuilder.ramp(midGray, levels = 0, step = 0.1, direction = StepDirection.LIGHTEN).isEmpty())
        assertTrue(RampBuilder.ramp(midGray, levels = -2, step = 0.1, direction = StepDirection.DARKEN).isEmpty())
    }

    @Test
    fun `invalid step yields empty ramp`() {
        assertTrue(RampBuilder.ramp(midGray, levels = 3, step = 0.0, direction = StepDirection.LIGHTEN).isEmpty())
        assertTrue(RampBuilder.ramp(midGray, levels = 3, step = Double.NaN, direction = StepDirection.LIGHTEN).isEmpty())
    }

    @Test
    fun `alpha preserved through ramp`() {
        val semi = 0x80808080.toInt()
        val ramp = RampBuilder.ramp(semi, levels = 2, step = 0.1, direction = StepDirection.LIGHTEN)
        assertEquals(0x80, alpha(ramp[0].argb))
        assertEquals(0x80, alpha(ramp[1].argb))
    }

    @Test
    fun `ramp is deterministic for same input`() {
        val first = RampBuilder.ramp(midGray, levels = 3, step = 0.1, direction = StepDirection.DARKEN)
        val second = RampBuilder.ramp(midGray, levels = 3, step = 0.1, direction = StepDirection.DARKEN)
        assertEquals(first.map { it.argb }.toList(), second.map { it.argb }.toList())
    }

    // —— ContrastPull 对比与拉修 ——

    @Test
    fun `black on white contrast is high`() {
        assertTrue(ContrastPull.contrastRatio(black, white) >= 10.0)
    }

    @Test
    fun `same color contrast is one`() {
        assertEquals(1.0, ContrastPull.contrastRatio(midGray, midGray), ContrastPull.EPS)
    }

    @Test
    fun `pull darkens insufficient light text on white`() {
        val before = ContrastPull.relativeLuminance(lightGray)
        val result = ContrastPull.pull(lightGray, white, maxSteps = 12)
        assertTrue(result.corrected)
        assertTrue(ContrastPull.relativeLuminance(result.argb) < before)
        assertTrue(result.stepsUsed > 0)
    }

    @Test
    fun `sufficient color returned unchanged`() {
        val result = ContrastPull.pull(black, white, maxSteps = 12)
        assertFalse(result.corrected)
        assertFalse(result.exhausted)
        assertEquals(0, result.stepsUsed)
        assertEquals(black, result.argb)
    }

    @Test
    fun `pull exhausted when max steps zero`() {
        val result = ContrastPull.pull(lightGray, white, maxSteps = 0)
        assertTrue(result.exhausted)
        assertEquals(0, result.stepsUsed)
    }

    // —— DeriveResolver 门面 ——

    @Test
    fun `resolver derives ramp against background`() {
        val outcome = DeriveResolver.derive(
            baseArgb = midGray,
            background = white,
            levels = 3,
            step = 0.15,
            direction = StepDirection.DARKEN,
        )
        assertTrue(outcome is DeriveResolver.DeriveOutcome.Derived)
        val derived = outcome as DeriveResolver.DeriveOutcome.Derived
        assertEquals(3, derived.steps.size)
        assertTrue(derived.corrected >= 0)
    }

    @Test
    fun `resolver invalid on out of range threshold`() {
        val outcome = DeriveResolver.derive(
            baseArgb = midGray,
            background = white,
            levels = 3,
            step = 0.1,
            direction = StepDirection.DARKEN,
            threshold = 30.0,
        )
        assertTrue(outcome is DeriveResolver.DeriveOutcome.Invalid)
    }

    @Test
    fun `resolver invalid on non positive levels`() {
        val outcome = DeriveResolver.derive(
            baseArgb = midGray,
            background = white,
            levels = 0,
            step = 0.1,
            direction = StepDirection.LIGHTEN,
        )
        assertTrue(outcome is DeriveResolver.DeriveOutcome.Invalid)
    }

    @Test
    fun `resolver invalid on non positive step`() {
        val outcome = DeriveResolver.derive(
            baseArgb = midGray,
            background = white,
            levels = 3,
            step = -0.2,
            direction = StepDirection.LIGHTEN,
        )
        assertTrue(outcome is DeriveResolver.DeriveOutcome.Invalid)
    }
}
