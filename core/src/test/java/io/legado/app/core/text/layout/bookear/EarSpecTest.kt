package io.legado.app.core.text.layout.bookear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①宽高 ≤0 判 invalid 返 none；②charSize ≤0 回落 minCharPx、
 * minCharPx ≤0 钳默认；③栏宽不足一字宽标 tooTight。
 */
class EarSpecTest {

    @Test
    fun `宽高 ≤0 判 invalid 返 none`() {
        // 改坏：坏几何仍画书耳，即咬进正文列。
        val zeroWidth = EarSpec.of(0f, 100f, 0f, mirror = true, charSizePx = 14f, minCharPx = 10f)
        assertTrue(zeroWidth.invalid)
        assertTrue(zeroWidth.drawNone)

        val negativeHeight = EarSpec.of(20f, -4f, 0f, mirror = true, charSizePx = 14f, minCharPx = 10f)
        assertTrue(negativeHeight.invalid)
        assertTrue(negativeHeight.drawNone)

        val fit = Fit.fit(zeroWidth, "卷三")
        assertEquals(FitStatus.NONE, fit.status)
        assertEquals("", fit.output)
    }

    @Test
    fun `charSize ≤0 回落 minCharPx，minCharPx ≤0 钳默认`() {
        // 改坏：坏字号漏回落，后续除法除零或落看不清的字。
        val fallBack = EarSpec.of(24f, 120f, 0f, mirror = true, charSizePx = 0f, minCharPx = 12f)
        assertTrue(fallBack.invalid)
        assertEquals(12f, fallBack.charSizePx, 0.001f)
        assertEquals(12f, fallBack.minCharPx, 0.001f)

        val defaultMin = EarSpec.of(24f, 120f, 0f, mirror = true, charSizePx = 0f, minCharPx = -3f)
        assertTrue(defaultMin.invalid)
        assertEquals(EarSpec.DEFAULT_MIN_CHAR_PX, defaultMin.minCharPx, 0.001f)
        assertEquals(EarSpec.DEFAULT_MIN_CHAR_PX, defaultMin.charSizePx, 0.001f)

        val good = EarSpec.of(24f, 120f, 0f, mirror = true, charSizePx = 14f, minCharPx = 10f)
        assertFalse(good.invalid)
        assertEquals(14f, good.charSizePx, 0.001f)
    }

    @Test
    fun `栏宽不足一字宽标 tooTight，并判单字列能否留`() {
        // 改坏：宽够一字仍标 tooTight，或过紧时不回传单字列可能性，即红。
        val charSize = 14f
        val tight = EarSpec.of(10f, 120f, 0f, mirror = true, charSizePx = charSize, minCharPx = 10f)
        assertTrue(tight.tooTight)
        assertTrue(tight.singleColumn)

        val noColumn = EarSpec.of(6f, 120f, 0f, mirror = true, charSizePx = charSize, minCharPx = 10f)
        assertTrue(noColumn.tooTight)
        assertFalse(noColumn.singleColumn)

        val loose = EarSpec.of(24f, 120f, 0f, mirror = true, charSizePx = charSize, minCharPx = 10f)
        assertFalse(loose.tooTight)
        assertTrue(loose.singleColumn)
    }
}
