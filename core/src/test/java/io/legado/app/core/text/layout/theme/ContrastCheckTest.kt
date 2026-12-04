package io.legado.app.core.text.layout.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG 对比度校验单测：黑白极值、同色下限、字号分档阈值、不达标建议色复算达标。
 */
class ContrastCheckTest {

    /** 夹具：绢帛底色。 */
    private val paper = ColorToken.opaque(247, 241, 230)

    @Test
    fun `黑白对比度为 21`() {
        assertEquals(21.0, ContrastCheck.ratio(ColorToken.BLACK, ColorToken.WHITE), 1e-9)
    }

    @Test
    fun `同色对比度为 1`() {
        val color = ColorToken.opaque(120, 90, 60)
        assertEquals(1.0, ContrastCheck.ratio(color, color), 1e-9)
    }

    @Test
    fun `大字号阈值低于小字号`() {
        assertTrue(ContrastCheck.LARGE_RATIO < ContrastCheck.BODY_RATIO)
        assertEquals(ContrastCheck.LARGE_RATIO, ContrastCheck.thresholdFor(20.0), 1e-9)
        assertEquals(ContrastCheck.BODY_RATIO, ContrastCheck.thresholdFor(14.0), 1e-9)

        val large = ContrastCheck.verdict(3.2, 20.0)
        assertTrue(large.large)
        assertTrue(large.passed)

        val small = ContrastCheck.verdict(3.2, 14.0)
        assertFalse(small.large)
        assertFalse(small.passed)
    }

    @Test
    fun `不达标建议色复算后达标`() {
        // 次要灰（155,150,135）压在绢帛底色上，常规正文档不达标
        val fg = ColorToken.opaque(155, 150, 135)
        val before = ContrastCheck.ratio(fg, paper)
        assertFalse(ContrastCheck.verdict(before, 14.0).passed)

        val suggestion = ContrastCheck.suggest(fg, paper, 14.0)
        val after = ContrastCheck.ratio(suggestion.color, paper)
        assertTrue(after >= ContrastCheck.BODY_RATIO - ContrastCheck.EPS)
        assertTrue(after >= before)
        assertEquals(ContrastCheck.Direction.DARKEN, suggestion.direction)
    }

    @Test
    fun `底色暗时建议方向为减淡`() {
        val darkBg = ColorToken.opaque(26, 20, 16)
        val weakFg = ColorToken.opaque(120, 110, 96)
        val suggestion = ContrastCheck.suggest(weakFg, darkBg, 14.0)
        assertEquals(ContrastCheck.Direction.LIGHTEN, suggestion.direction)
    }
}
