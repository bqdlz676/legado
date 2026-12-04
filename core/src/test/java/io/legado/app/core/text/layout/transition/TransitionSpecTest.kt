package io.legado.app.core.text.layout.transition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 转场规格单测：负时长回落默认、全 0 钳最小 1ms、合法取值原样生效。纯 JVM 夹具，不读资产、不联网。
 */
class TransitionSpecTest {

    // ① 任一段为负：判 invalid，三段回落默认 900/260/360，缓动回落 EASE_OUT。
    @Test
    fun `negative segment invalid and falls back to defaults`() {
        val spec = TransitionSpec(-1L, 300L, 400L, Easing.LINEAR)
        assertTrue(spec.invalid)
        assertEquals(TransitionSpec.DEFAULT_HOLD_MS, spec.effectiveHoldMs)
        assertEquals(TransitionSpec.DEFAULT_FADE_IN_MS, spec.effectiveFadeInMs)
        assertEquals(TransitionSpec.DEFAULT_FADE_OUT_MS, spec.effectiveFadeOutMs)
        assertEquals(Easing.EASE_OUT, spec.effectiveEasing)

        val specOut = TransitionSpec(300L, 400L, -5L, Easing.OVERSHOOT)
        assertTrue(specOut.invalid)
        assertEquals(TransitionSpec.DEFAULT_HOLD_MS, specOut.effectiveHoldMs)
        assertEquals(TransitionSpec.DEFAULT_FADE_IN_MS, specOut.effectiveFadeInMs)
        assertEquals(TransitionSpec.DEFAULT_FADE_OUT_MS, specOut.effectiveFadeOutMs)
        assertEquals(Easing.EASE_OUT, specOut.effectiveEasing)
    }

    // ② 三段全 0：判 invalid，每段给最小 1ms，缓动保留入参。
    @Test
    fun `all zero invalid and floored to one millisecond`() {
        val spec = TransitionSpec(0L, 0L, 0L, Easing.LINEAR)
        assertTrue(spec.invalid)
        assertEquals(TransitionSpec.MIN_SEGMENT_MS, spec.effectiveHoldMs)
        assertEquals(TransitionSpec.MIN_SEGMENT_MS, spec.effectiveFadeInMs)
        assertEquals(TransitionSpec.MIN_SEGMENT_MS, spec.effectiveFadeOutMs)
        assertEquals(Easing.LINEAR, spec.effectiveEasing)
    }

    // 合法非负规格原样生效，不判 invalid。
    @Test
    fun `valid nonnegative spec passes through`() {
        val spec = TransitionSpec(800L, 240L, 320L, Easing.OVERSHOOT)
        assertFalse(spec.invalid)
        assertEquals(800L, spec.effectiveHoldMs)
        assertEquals(240L, spec.effectiveFadeInMs)
        assertEquals(320L, spec.effectiveFadeOutMs)
        assertEquals(Easing.OVERSHOOT, spec.effectiveEasing)
    }
}
