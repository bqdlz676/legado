package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 六槽文本样式纯 JVM 单测（S1：H4 字号夹取 / H5 颜色 0 值语义 / H6 单行省略契约）。
 *
 * 只测 [InkChromeStyles.from] 与归一化结果，不触 Compose、不触 View、不触配置持久化。
 */
class InkChromeStyleTest {

    @Test
    fun `size inside 5··50 passes through as float`() {
        val style = InkChromeStyles.from(18, 0)
        assertEquals(18f, style.fontSizeSp, 0.0001f)
    }

    @Test
    fun `size above 50 clamped to 50`() {
        val style = InkChromeStyles.from(80, 0)
        assertEquals(50f, style.fontSizeSp, 0.0001f)
    }

    @Test
    fun `size below 5 but positive clamped to 5`() {
        val style = InkChromeStyles.from(3, 0)
        assertEquals(5f, style.fontSizeSp, 0.0001f)
    }

    @Test
    fun `zero size falls back to 12f`() {
        val style = InkChromeStyles.from(0, 0)
        assertEquals(12f, style.fontSizeSp, 0.0001f)
    }

    @Test
    fun `negative size falls back to 12f`() {
        val style = InkChromeStyles.from(-7, 0)
        assertEquals(12f, style.fontSizeSp, 0.0001f)
    }

    @Test
    fun `zero color keeps colorArgb zero meaning default token`() {
        val style = InkChromeStyles.from(14, 0)
        assertEquals(0, style.colorArgb)
    }

    @Test
    fun `non-zero color keeps raw argb unchanged`() {
        val argb = 0xFF5C4F3A.toInt()
        val style = InkChromeStyles.from(14, argb)
        assertEquals(argb, style.colorArgb)
    }

    @Test
    fun `default contract stays single line with ellipsis`() {
        val style = InkChromeStyles.from(14, 0)
        assertEquals(1, style.maxLines)
        assertTrue(style.overflowEllipsis)
    }
}
