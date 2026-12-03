package io.legado.app.core.text.layout.hairline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发丝线规格判定单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①密度 ≤0 / 宽度 <0 判 invalid 回落默认；②widthDp=0 标 zeroWidth 且不产出可见线。
 */
class HairSpecTest {

    // ① density ≤0 / 非有限，或 widthDp <0 / 非有限 → invalid，回落到默认密度与默认线宽。
    @Test
    fun `非法密度或非法宽度判 invalid 并回落默认`() {
        val zeroDensity = HairSpec.of(1f, 0f, HairAxis.HORIZONTAL)
        assertTrue(zeroDensity.invalid)
        assertFalse(zeroDensity.zeroWidth)
        assertEquals(HairSpec.FALLBACK_DENSITY, zeroDensity.density, 0f)
        assertEquals(HairSpec.FALLBACK_WIDTH_DP, zeroDensity.widthDp, 0f)

        val negativeDensity = HairSpec.of(1f, -2f, HairAxis.VERTICAL)
        assertTrue(negativeDensity.invalid)

        val nanDensity = HairSpec.of(1f, Float.NaN, HairAxis.HORIZONTAL)
        assertTrue(nanDensity.invalid)

        val negativeWidth = HairSpec.of(-3f, 2f, HairAxis.HORIZONTAL)
        assertTrue(negativeWidth.invalid)
        assertEquals(HairSpec.FALLBACK_WIDTH_DP, negativeWidth.widthDp, 0f)

        val nanWidth = HairSpec.of(Float.NaN, 2f, HairAxis.VERTICAL)
        assertTrue(nanWidth.invalid)

        val valid = HairSpec.of(0.5f, 2f, HairAxis.HORIZONTAL)
        assertFalse(valid.invalid)
        assertFalse(valid.zeroWidth)
    }

    // ② widthDp=0 标 zeroWidth；吸附回执线宽 0，不产出可见线（不许被抬成 1px）。
    @Test
    fun `零宽标 zeroWidth 且吸附后不画可见线`() {
        val zero = HairSpec.of(0f, 2f, HairAxis.HORIZONTAL)
        assertTrue(zero.zeroWidth)
        assertFalse(zero.invalid)

        val snap = HairSnap.snap(zero, xPx = 12f, yPx = 30f)
        assertTrue(snap.zeroWidth)
        assertEquals(0, snap.widthPx)
        assertFalse(snap.raised)
        assertFalse(snap.fat)
    }
}
