package io.legado.app.core.text.layout.colophon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落款规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①charSize ≤0 钳 16 标 clamped；②留白比例越界钳制标 clamped；
 * ③sealSize ≤0 钳两字宽标 clamped。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ColophonSpecTest {

    @Test
    fun `charSize 非正钳到 16 并标 clamped`() {
        // 改坏：零 / 负字身漏钳，或钳了不标 clamped，即红。
        val zero = ColophonSpec.of(charSizePx = 0, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)
        assertEquals(16, zero.charSizePx)
        assertTrue(zero.clamped)

        val negative = ColophonSpec.of(charSizePx = -7, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)
        assertEquals(16, negative.charSizePx)
        assertTrue(negative.clamped)

        val good = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)
        assertFalse(good.clamped)
    }

    @Test
    fun `留白比例越界钳制并标 clamped`() {
        // 改坏：>0.8 未钳到 0.8、<0 未钳到 0，或钳了不标 clamped，即红。
        val tooHigh = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 1.5, sealSizePx = 32)
        assertEquals(0.8, tooHigh.topWhitespaceRatio, 0.0)
        assertTrue(tooHigh.clamped)

        val negative = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = -0.2, sealSizePx = 32)
        assertEquals(0.0, negative.topWhitespaceRatio, 0.0)
        assertTrue(negative.clamped)

        val good = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 32)
        assertFalse(good.clamped)
    }

    @Test
    fun `sealSize 非正钳到两字宽并标 clamped`() {
        // 改坏：零 / 负印宽漏钳，或钳成一字宽 / 不标 clamped，即红。
        val zero = ColophonSpec.of(charSizePx = 16, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = 0)
        assertEquals(32, zero.sealSizePx)
        assertTrue(zero.clamped)

        val negative = ColophonSpec.of(charSizePx = 20, lineGapPx = 4, topWhitespaceRatio = 0.5, sealSizePx = -5)
        assertEquals(40, negative.sealSizePx)
        assertTrue(negative.clamped)
    }
}
