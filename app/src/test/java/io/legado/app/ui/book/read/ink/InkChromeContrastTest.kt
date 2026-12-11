package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对比度纯函数单测（离线 JVM，不触 Android / 主题 / View）。
 *
 * 覆盖：黑白 21、同色 1、对称互换、已知灰阶、纯红、零输入不崩、回退生效、
 * alpha 忽略、结果夹取 1..21、深浅灰序关系。
 */
class InkChromeContrastTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val gray80 = 0xFF808080.toInt()
    private val pureRed = 0xFFFF0000.toInt()
    private val darkGray = 0xFF333333.toInt()
    private val lightGray = 0xFFCCCCCC.toInt()

    @Test
    fun `白字黑底对比度 21`() {
        assertEquals(21.0, InkChromeContrast.contrastRatio(white, black), 1e-9)
    }

    @Test
    fun `同色对比度 1`() {
        assertEquals(1.0, InkChromeContrast.contrastRatio(black, black), 1e-9)
        assertEquals(1.0, InkChromeContrast.contrastRatio(white, white), 1e-9)
    }

    @Test
    fun `对比度对称 前景背景互换相等`() {
        val one = InkChromeContrast.contrastRatio(gray80, white)
        val other = InkChromeContrast.contrastRatio(white, gray80)
        assertEquals(one, other, 1e-9)
    }

    @Test
    fun `已知灰阶 808080 对白约 3.95`() {
        assertEquals(3.95, InkChromeContrast.contrastRatio(gray80, white), 0.02)
    }

    @Test
    fun `纯红对白约 4.0`() {
        assertEquals(4.0, InkChromeContrast.contrastRatio(pureRed, white), 0.02)
    }

    @Test
    fun `零输入不崩 黑亮度 0`() {
        assertEquals(0.0, InkChromeContrast.relativeLuminance(0), 1e-9)
    }

    @Test
    fun `零输入对比度夹在 1 到 21`() {
        assertEquals(1.0, InkChromeContrast.contrastRatio(0, 0), 1e-9)
        assertEquals(21.0, InkChromeContrast.contrastRatio(0, white), 1e-9)
    }

    @Test
    fun `首选色不达标回退保底色`() {
        // 黑字落黑底：对比度 1 < 3.0，回退白色。
        assertEquals(white, InkChromeContrast.pickReadableOn(black, black, white))
    }

    @Test
    fun `首选色达标不回退`() {
        // 白字落黑底：对比度 21 ≥ 3.0，保留首选白色。
        assertEquals(white, InkChromeContrast.pickReadableOn(black, white, black))
    }

    @Test
    fun `alpha 忽略 透明黑与不透明黑亮度相同`() {
        val transparentBlack = 0x00000000
        assertEquals(
            InkChromeContrast.relativeLuminance(black),
            InkChromeContrast.relativeLuminance(transparentBlack),
            1e-9,
        )
    }

    @Test
    fun `对比度结果夹在 1 到 21 不越界`() {
        val ratio = InkChromeContrast.contrastRatio(black, black)
        assertTrue(ratio >= InkChromeContrast.MIN_CONTRAST)
        assertTrue(ratio <= InkChromeContrast.MAX_CONTRAST)
        val reversed = InkChromeContrast.contrastRatio(white, white)
        assertTrue(reversed in InkChromeContrast.MIN_CONTRAST..InkChromeContrast.MAX_CONTRAST)
    }

    @Test
    fun `深灰对白对比度高于浅灰对白`() {
        assertTrue(
            InkChromeContrast.contrastRatio(darkGray, white) >
                InkChromeContrast.contrastRatio(lightGray, white),
        )
    }
}
