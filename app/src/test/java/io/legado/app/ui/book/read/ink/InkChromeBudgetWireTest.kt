package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壳层字号预算裁决纯函数单测（W7-A，离线 JVM；不构造 Compose / Android 类型，
 * 视口高 / 正文保底高 / 底栏高均以 dp 浮点入参）。
 *
 * 覆盖五类口径：
 *  - 常规屏 800dp / 窄屏 400dp + 12sp：可用高度充足，不降档并返回原实例；
 *  - 巨字号 30sp：两行总高超预算，按 1sp 步进降档且不低于 9sp；
 *  - 正文保底高 ≥ 视口高（可用 ≤0）：落到 minSp，不崩；
 *  - 底栏吃掉一半高度：余量被底栏压缩，触发降档；
 *  - 等价性：字号没变返回同一实例；确有下压只 copy 字号，颜色 / 行数 / 省略保留。
 *
 * 口径常量：[InkChromeBudget.BODY_MIN_HEIGHT_DP] = 120dp；
 * 行高系数 [InkChromeMetrics.LINE_HEIGHT_FACTOR] = 1.45；默认四边距各 6dp、线厚 1dp。
 * 两行总高 `rows(s) = 2.9·s + 26`（默认边距 / 线厚口径）。
 */
class InkChromeBudgetWireTest {

    private companion object {
        /** 默认四边距：页眉上 / 下、页脚上 / 下各 6dp。 */
        const val HEADER_TOP = 6f
        const val HEADER_BOTTOM = 6f
        const val FOOTER_TOP = 6f
        const val FOOTER_BOTTOM = 6f
    }

    @Test
    fun `常规 800dp 12sp 不降档 原样返回同一实例 零变化`() {
        // available = 800 − 120 − 0 = 680dp；rows(12) = 60.8dp ≤ 680dp，常规排版。
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 800f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertSame(style, result)
        assertEquals(12f, result.fontSizeSp, 0f)
    }

    @Test
    fun `窄屏 400dp 12sp 不降档`() {
        // available = 400 − 120 − 0 = 280dp；rows(12) = 60.8dp ≤ 280dp，余量充足。
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 400f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertSame(style, result)
        assertEquals(12f, result.fontSizeSp, 0f)
    }

    @Test
    fun `400dp 30sp 巨字号 两行超预算 降档后不低于 9sp`() {
        // 分屏 / 短屏口径：正文保底高显式抬高到 300dp，available = 400 − 300 = 100dp；
        // rows(30) = 113dp > 100dp；rows(25) = 98.5dp ≤ 100dp，rows(26) = 101.4dp > 100dp。
        val style = ChromeTextStyle(fontSizeSp = 30f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 400f,
            bodyMinHeightDp = 300f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(25f, result.fontSizeSp, 0f)
        assertTrue(result.fontSizeSp >= 9f)
        assertTrue(result.fontSizeSp < 30f)
    }

    @Test
    fun `正文保底高不小于视口高 可用为 0 落到 minSp 不崩`() {
        // viewH = 100dp < bodyMin = 120dp，available 夹 0；fitFontSizeSp 对 ≤0 余量
        // 回落 minSp.coerceAtLeast(1f)，不抛异常、不产负字号。
        val style = ChromeTextStyle(fontSizeSp = 30f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 100f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(9f, result.fontSizeSp, 0f)
        assertTrue(result.fontSizeSp >= 9f)
    }

    @Test
    fun `可用高度为负 夹 0 不崩`() {
        // viewH = 50dp、bodyMin = 120dp、bottomBar = 60dp → 原值 −130dp，夹 0；
        // 12sp 依旧触底 minSp，函数不抛异常。
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 50f,
            bottomBarDp = 60f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(9f, result.fontSizeSp, 0f)
        assertTrue(result.fontSizeSp >= 9f)
    }

    @Test
    fun `底栏吃掉一半高度 余量被压缩 触发降档`() {
        // viewH = 400dp、bottomBar = 200dp（占一半）、bodyMin = 120dp → available = 80dp；
        // rows(30) = 113dp > 80dp；rows(18) = 78.2dp ≤ 80dp，rows(19) = 81.1dp > 80dp。
        val style = ChromeTextStyle(fontSizeSp = 30f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 400f,
            bottomBarDp = 200f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(18f, result.fontSizeSp, 0f)
        assertTrue(result.fontSizeSp < 30f)
        assertTrue(result.fontSizeSp >= 9f)
    }

    @Test
    fun `fitted 等于原字号 返回同一实例`() {
        // avail = 150 − 120 = 30dp；rows(7) = 46.3dp > 30dp，进入降档流程；
        // 7sp 已低于下限 9sp：fitFontSizeSp 对低于下限的字号原样返回，不下压；
        // 等价性裁决须返回入参同一实例，不新建 copy。
        val style = ChromeTextStyle(fontSizeSp = 7f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 150f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertSame(style, result)
        assertEquals(7f, result.fontSizeSp, 0f)
    }

    @Test
    fun `确有下压时 只 copy 字号 颜色行数省略配置保留`() {
        val style = ChromeTextStyle(
            fontSizeSp = 30f,
            colorArgb = 0x112233,
            maxLines = 1,
            overflowEllipsis = false,
        )
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 100f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(9f, result.fontSizeSp, 0f)
        assertEquals(style.colorArgb, result.colorArgb)
        assertEquals(style.maxLines, result.maxLines)
        assertEquals(style.overflowEllipsis, result.overflowEllipsis)
    }
}
