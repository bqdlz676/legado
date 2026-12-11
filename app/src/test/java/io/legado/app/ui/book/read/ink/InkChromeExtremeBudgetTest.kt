package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 极端配置预算 / 字号 / 行高专纯函数单测（离线 JVM，不触 Android / Compose / 配置 / 时钟）。
 *
 * 覆盖维度：
 *  - fontScale 边界 0.85 / 1.0 / 1.3 / 1.5 / 2.0：槽宽 em 容量随倍率单调收缩、恒为正，
 *    非正倍率回落 0em，不产负 em；超长文本在各倍率下预截断后短于原串。
 *  - 屏高边界 480 / 600 / 800 / 1200dp：12sp 常规排版不降档；小屏 / 超大字号降档收口
 *    到 [InkChromeMetrics.MIN_CHROME_FONT_SP]（9sp），不出现低于下限的字号，行高非负、非 NaN。
 *  - 行高系数 [InkChromeMetrics.LINE_HEIGHT_FACTOR] = 1.45：9sp..50sp 各行高为正，
 *    页眉 / 页脚装饰线 y 兜底在 1dp 以上，不出现 0 或负 y。
 *
 * 口径常量：正文保底高 [InkChromeBudget.BODY_MIN_HEIGHT_DP] = 120dp；默认四边距
 * 页眉上 / 下、页脚上各 6dp，页脚下 66dp（6dp 配置 + 60dp 底栏预留，同几何账本）。
 */
class InkChromeExtremeBudgetTest {

    private companion object {
        const val HEADER_TOP = 6f
        const val HEADER_BOTTOM = 6f
        const val FOOTER_TOP = 6f
        const val FOOTER_BOTTOM = 66f
        const val MIN_SP = 9f
        val FONT_SCALES = listOf(0.85f, 1.0f, 1.3f, 1.5f, 2.0f)
    }

    // ---- fontScale 边界：槽宽 em 容量 ----

    @Test
    fun `fontScale 0.85 槽宽 em 容量为正且高于 1 档`() {
        val em = InkChromeLayout.slotWidthEm(40f, 12f, 0.85f)
        assertTrue(em > 0f)
        assertEquals(40f / (12f * 0.85f), em, 1e-4f)
        assertTrue(em > InkChromeLayout.slotWidthEm(40f, 12f, 1f))
    }

    @Test
    fun `fontScale 1.0 半角同尺 40dp 12sp 为 3.333em`() {
        assertEquals(40f / 12f, InkChromeLayout.slotWidthEm(40f, 12f, 1f), 1e-4f)
    }

    @Test
    fun `fontScale 1.3 容量按 1 比 1.3 收缩`() {
        val at13 = InkChromeLayout.slotWidthEm(40f, 12f, 1.3f)
        assertEquals(40f / (12f * 1.3f), at13, 1e-4f)
        assertTrue(at13 < InkChromeLayout.slotWidthEm(40f, 12f, 1f))
    }

    @Test
    fun `fontScale 1.5 与 2.0 容量随倍率单调下降 不产负 em`() {
        val ems = FONT_SCALES.map { InkChromeLayout.slotWidthEm(40f, 12f, it) }
        ems.forEach { assertTrue("em 容量必须为正: $it", it > 0f) }
        for (i in 1 until ems.size) {
            assertTrue("倍率递增容量应递减: ${ems[i - 1]} > ${ems[i]}", ems[i - 1] > ems[i])
        }
    }

    @Test
    fun `fontScale 非正 折算 0em 不产负 em`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, 0f), 0f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, -2f), 0f)
    }

    @Test
    fun `五档 fontScale 下超长书名预截断结果均短于原串`() {
        val title = "木".repeat(60)
        FONT_SCALES.forEach { scale ->
            val out: String? = InkChromeLayout.preTruncatedText(
                text = title,
                slotWidthDp = 40f,
                fontSizeSp = 12f,
                overflowEllipsis = true,
                fontScale = scale,
            )
            assertTrue("倍率 $scale 下应给出预截断结果", out != null && out.length < title.length)
        }
    }

    // ---- 屏高边界：常规排版不降档 ----

    @Test
    fun `屏高 1200dp 12sp 常规排版原样返回 不降档`() {
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 1200f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertSame(style, result)
        assertEquals(12f, result.fontSizeSp, 0f)
    }

    @Test
    fun `屏高 800dp 12sp 派生保底路径回归锚 不降档`() {
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyleFor(
            fontSizeSp = 12f,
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
    fun `屏高 600dp 与 480dp 12sp 两行总高未超预算 字号保持 12sp`() {
        listOf(600f, 480f).forEach { viewHeight ->
            val result = InkChromeBudget.fitStyle(
                preferred = ChromeTextStyle(fontSizeSp = 12f),
                viewHeightDp = viewHeight,
                headerTopDp = HEADER_TOP,
                headerBottomDp = HEADER_BOTTOM,
                footerTopDp = FOOTER_TOP,
                footerBottomDp = FOOTER_BOTTOM,
            )
            assertEquals("屏高 $viewHeight 不应降档", 12f, result.fontSizeSp, 0f)
            val lineHeight = result.fontSizeSp * InkChromeMetrics.LINE_HEIGHT_FACTOR
            assertTrue(lineHeight >= 0f)
            assertTrue(lineHeight.isFinite())
        }
    }

    // ---- 保底降档：触底 9sp 收口 ----

    @Test
    fun `小屏 50sp 降档收口不低于 9sp 行高不为负不为 NaN`() {
        val result = InkChromeBudget.fitStyleFor(
            fontSizeSp = 50f,
            preferred = ChromeTextStyle(fontSizeSp = 50f),
            viewHeightDp = 100f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(MIN_SP, result.fontSizeSp, 0f)
        assertTrue(result.fontSizeSp >= MIN_SP)
        val lineHeight = result.fontSizeSp * InkChromeMetrics.LINE_HEIGHT_FACTOR
        assertTrue(lineHeight >= 0f)
        assertTrue(lineHeight.isFinite())
        assertFalse(lineHeight.isNaN())
    }

    @Test
    fun `fitFontSizeSp 触底 9sp 仍放不下 不再向下越界`() {
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 50f,
            availableHeightDp = 50f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(MIN_SP, size, 0f)
        assertTrue(size >= MIN_SP)
    }

    // ---- 行高 / 装饰线 y 边界 ----

    @Test
    fun `9sp 到 50sp 各行高为正 装饰线 y 不落零或负`() {
        listOf(9f, 12f, 20f, 50f).forEach { size ->
            val textHeight = size * InkChromeMetrics.LINE_HEIGHT_FACTOR
            assertTrue("行高必须为正: $textHeight", textHeight > 0f)
            val headerY = InkChromeMetrics.headerLineYDp(
                topDp = 6,
                fontSizeSp = size,
                bottomDp = 6,
            )
            val footerY = InkChromeMetrics.footerLineYDp(
                fontSizeSp = size,
                bottomDp = FOOTER_BOTTOM,
            )
            assertTrue("页眉线 y 不得低于 1dp: $headerY", headerY >= 1f)
            assertTrue("页脚线 y 不得低于 1dp: $footerY", footerY >= 1f)
        }
    }
}
