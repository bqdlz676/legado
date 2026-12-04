package io.legado.app.core.text.layout.seal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印面规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①sizePx ≤0 钳 64 标 clamped；②borderPx 过宽 / 负值钳制标 clamped；
 * ③innerPx ≤0 判 invalid。每条用例标注「改坏哪条生产规则会让它红」。
 */
class SealSpecTest {

    @Test
    fun `sizePx 非正钳到 64 并标 clamped`() {
        // 改坏：零 / 负边长漏钳，或钳了不标 clamped，即红。
        val zero = SealSpec.of(sizePx = 0, borderPx = 8, style = SealStyle.ZHU_WEN)
        assertEquals(64, zero.sizePx)
        assertTrue(zero.clamped)

        val negative = SealSpec.of(sizePx = -12, borderPx = 8, style = SealStyle.BAI_WEN)
        assertEquals(64, negative.sizePx)
        assertTrue(negative.clamped)

        val good = SealSpec.of(sizePx = 64, borderPx = 8, style = SealStyle.ZHU_WEN)
        assertFalse(good.clamped)
    }

    @Test
    fun `borderPx 过宽与负值钳制并标 clamped`() {
        // 改坏：边框 ≥ 边长三分之一漏钳、负值漏钳，或钳了不标 clamped，即红。
        val tooWide = SealSpec.of(sizePx = 64, borderPx = 30, style = SealStyle.ZHU_WEN)
        assertTrue(tooWide.clamped)
        assertTrue(tooWide.borderPx < 64 / 3)
        assertTrue(tooWide.innerPx > 0)

        val negative = SealSpec.of(sizePx = 64, borderPx = -4, style = SealStyle.ZHU_WEN)
        assertTrue(negative.clamped)
        assertEquals(0, negative.borderPx)
    }

    @Test
    fun `innerPx 非正判 invalid`() {
        // 改坏：内空 ≤0 不标 invalid，或内空算错，即红。
        val collapsed = SealSpec.of(sizePx = 2, borderPx = 1, style = SealStyle.ZHU_WEN)
        assertEquals(0, collapsed.innerPx)
        assertTrue(collapsed.invalid)

        val roomy = SealSpec.of(sizePx = 64, borderPx = 8, style = SealStyle.ZHU_WEN)
        assertFalse(roomy.invalid)
        assertEquals(48, roomy.innerPx)
    }
}
