package io.legado.app.core.text.layout.ribbon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绶带文字适配单测：超宽按比例缩号、触下限仍不够截尾并给容量。纯 JVM 夹具。
 */
class RibbonFitTest {

    // ⑩ 放不下：先按比例缩号，触下限仍不够标 truncated，并给出可容纳字数。
    @Test
    fun `overflow shrinks to floor then truncates with capacity`() {
        val spec = RibbonSpec.of(28f, 2f, 2f, 60f)
        val fit = RibbonFitOps.fit("第一章".repeat(10), spec, charSizePx = 18f)

        assertTrue(fit.shrunk)
        assertTrue(fit.truncated)
        assertEquals(RibbonFitOps.DEFAULT_MIN_SIZE_PX, fit.finalCharSizePx, 1e-6f)
        assertEquals(56f, fit.availableWidthPx, 1e-6f)
        assertEquals(5, fit.capacityChars)
        assertEquals(5, fit.charCount)
    }

    // 放得下：不缩不截，保留全部字，起始字号原样。
    @Test
    fun `fitting text keeps size and all chars`() {
        val spec = RibbonSpec.of(28f, 2f, 2f, 200f)
        val fit = RibbonFitOps.fit("第一章", spec, charSizePx = 18f)
        assertFalse(fit.shrunk)
        assertFalse(fit.truncated)
        assertEquals(18f, fit.finalCharSizePx, 1e-6f)
        assertEquals(3, fit.charCount)
        assertEquals(10, fit.capacityChars)
    }

    // 空串：零容量，不缩不截。
    @Test
    fun `empty text yields zero capacity`() {
        val spec = RibbonSpec.of(28f, 2f, 2f, 200f)
        val fit = RibbonFitOps.fit("", spec)
        assertFalse(fit.shrunk)
        assertFalse(fit.truncated)
        assertEquals(0, fit.charCount)
        assertEquals(0, fit.capacityChars)
    }
}
