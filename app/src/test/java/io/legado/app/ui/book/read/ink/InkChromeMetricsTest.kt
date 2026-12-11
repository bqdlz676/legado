package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉 / 页脚边距 + 安全区 + 装饰线 y 纯函数单测（离线 JVM，不触 Android / Compose / 配置）。
 *
 * 覆盖：八值按位置映射不错位、负边距归零、页眉顶 / 页脚底与安全区取 max、
 * 安全区负值归一、density ≤ 0 兜底、px→dp 换算、安全区小数取整；
 * 装饰线 y 随字号 / 边距跟随、极小值兜底、行高系数口径固定；
 * 两行总高公式、按可用高度降档字号、低 dpi 线宽 hairline 兜底。
 */
class InkChromeMetricsTest {

    @Test
    fun `页眉八值按位置映射 左右顶底不错位`() {
        val row = InkChromeMetrics.headerPadding(
            leftDp = 11,
            rightDp = 22,
            topDp = 33,
            bottomDp = 44,
            topSafeDp = 0f,
        )
        assertEquals(11f, row.leftDp, 0f)
        assertEquals(33f, row.topDp, 0f)
        assertEquals(22f, row.rightDp, 0f)
        assertEquals(44f, row.bottomDp, 0f)
    }

    @Test
    fun `页脚八值按位置映射 左右顶底不错位`() {
        val row = InkChromeMetrics.footerPadding(
            leftDp = 55,
            rightDp = 66,
            topDp = 77,
            bottomDp = 88,
            bottomSafeDp = 0f,
        )
        assertEquals(55f, row.leftDp, 0f)
        assertEquals(77f, row.topDp, 0f)
        assertEquals(66f, row.rightDp, 0f)
        assertEquals(88f, row.bottomDp, 0f)
    }

    @Test
    fun `页眉负边距全部夹到零`() {
        val row = InkChromeMetrics.headerPadding(
            leftDp = -1,
            rightDp = -2,
            topDp = -3,
            bottomDp = -4,
            topSafeDp = 0f,
        )
        assertEquals(0f, row.leftDp, 0f)
        assertEquals(0f, row.topDp, 0f)
        assertEquals(0f, row.rightDp, 0f)
        assertEquals(0f, row.bottomDp, 0f)
    }

    @Test
    fun `页脚负边距全部夹到零`() {
        val row = InkChromeMetrics.footerPadding(
            leftDp = -5,
            rightDp = -6,
            topDp = -7,
            bottomDp = -8,
            bottomSafeDp = 0f,
        )
        assertEquals(0f, row.leftDp, 0f)
        assertEquals(0f, row.topDp, 0f)
        assertEquals(0f, row.rightDp, 0f)
        assertEquals(0f, row.bottomDp, 0f)
    }

    @Test
    fun `页眉顶部 安全区大于配置时取安全区`() {
        val row = InkChromeMetrics.headerPadding(
            leftDp = 16,
            rightDp = 16,
            topDp = 6,
            bottomDp = 6,
            topSafeDp = 24.0f,
        )
        assertEquals(24f, row.topDp, 0f)
        assertEquals(6f, row.bottomDp, 0f)
        assertEquals(16f, row.leftDp, 0f)
        assertEquals(16f, row.rightDp, 0f)
    }

    @Test
    fun `页眉顶部 配置大于安全区时取配置`() {
        val row = InkChromeMetrics.headerPadding(
            leftDp = 16,
            rightDp = 16,
            topDp = 30,
            bottomDp = 6,
            topSafeDp = 24.0f,
        )
        assertEquals(30f, row.topDp, 0f)
    }

    @Test
    fun `页脚底部 安全区大于配置时取安全区并四舍五入`() {
        val row = InkChromeMetrics.footerPadding(
            leftDp = 16,
            rightDp = 16,
            topDp = 6,
            bottomDp = 6,
            bottomSafeDp = 16.7f,
        )
        assertEquals(17f, row.bottomDp, 0f)
        assertEquals(6f, row.topDp, 0f)
    }

    @Test
    fun `安全区为负按零处理 不额外抬边距`() {
        val header = InkChromeMetrics.headerPadding(
            leftDp = 16,
            rightDp = 16,
            topDp = 6,
            bottomDp = 6,
            topSafeDp = -8f,
        )
        assertEquals(6f, header.topDp, 0f)
        val footer = InkChromeMetrics.footerPadding(
            leftDp = 16,
            rightDp = 16,
            topDp = 6,
            bottomDp = 6,
            bottomSafeDp = -8f,
        )
        assertEquals(6f, footer.bottomDp, 0f)
    }

    @Test
    fun `density 小于等于零 兜底返回零 dp`() {
        assertEquals(0f, InkChromeMetrics.dpToSafeDp(100, 0f), 0f)
        assertEquals(0f, InkChromeMetrics.dpToSafeDp(100, -1f), 0f)
    }

    @Test
    fun `正常 density 下 px 换算 dp`() {
        assertEquals(24f, InkChromeMetrics.dpToSafeDp(48, 2f), 0f)
        assertEquals(0f, InkChromeMetrics.dpToSafeDp(0, 2f), 0f)
    }

    @Test
    fun `安全区小数四舍五入到整数 dp 不落半像素边距`() {
        val row = InkChromeMetrics.headerPadding(
            leftDp = 16,
            rightDp = 16,
            topDp = 6,
            bottomDp = 6,
            topSafeDp = 10.6f,
        )
        assertEquals(11f, row.topDp, 0f)
    }

    // ---- H7b：装饰线 y 跟随行高 / 字号 ----

    @Test
    fun `页眉线 y 随字号变大而变大`() {
        val small = InkChromeMetrics.headerLineYDp(topDp = 6, fontSizeSp = 12f, bottomDp = 6)
        val large = InkChromeMetrics.headerLineYDp(topDp = 6, fontSizeSp = 20f, bottomDp = 6)
        assertTrue(large > small)
        assertEquals(26.4f, small, 0.01f)
        assertEquals(38.0f, large, 0.01f)
    }

    @Test
    fun `页眉线 y 随上边距变大而变大`() {
        val small = InkChromeMetrics.headerLineYDp(topDp = 6, fontSizeSp = 12f, bottomDp = 6)
        val large = InkChromeMetrics.headerLineYDp(topDp = 20, fontSizeSp = 12f, bottomDp = 6)
        assertTrue(large > small)
        assertEquals(40.4f, large, 0.01f)
    }

    @Test
    fun `页眉线 y 极小值兜底 不出现零或负`() {
        val y = InkChromeMetrics.headerLineYDp(topDp = 0, fontSizeSp = 0f, bottomDp = 0)
        assertTrue(y >= 1f)
    }

    @Test
    fun `页眉线负边距夹零后仍按行高兜底`() {
        val y = InkChromeMetrics.headerLineYDp(topDp = -5, fontSizeSp = 8f, bottomDp = -3)
        assertTrue(y >= 1f)
        assertEquals(11.6f, y, 0.01f)
    }

    @Test
    fun `页脚线 y 随底边距单调变大`() {
        val small = InkChromeMetrics.footerLineYDp(fontSizeSp = 12f, bottomDp = 6)
        val large = InkChromeMetrics.footerLineYDp(fontSizeSp = 12f, bottomDp = 16)
        assertTrue(large > small)
        assertEquals(29.4f, small, 0.01f)
        assertEquals(39.4f, large, 0.01f)
    }

    @Test
    fun `页脚线 y 随字号变大而变大`() {
        val small = InkChromeMetrics.footerLineYDp(fontSizeSp = 12f, bottomDp = 6)
        val large = InkChromeMetrics.footerLineYDp(fontSizeSp = 20f, bottomDp = 6)
        assertTrue(large > small)
        assertEquals(41.0f, large, 0.01f)
    }

    @Test
    fun `页脚线 y 极小值兜底 不出现零或负`() {
        val y = InkChromeMetrics.footerLineYDp(fontSizeSp = 0f, bottomDp = 0)
        assertTrue(y >= 1f)
    }

    @Test
    fun `页眉文本高按 1·45 倍字号估算 行高系数口径固定`() {
        // 行高 = 12 * 1.45 = 17.4；y = top 6 + 17.4 + bottom 6/2 = 26.4。
        val y = InkChromeMetrics.headerLineYDp(topDp = 6, fontSizeSp = 12f, bottomDp = 6)
        assertEquals(26.4f, y, 0.01f)
        assertEquals(1.45f, InkChromeMetrics.LINE_HEIGHT_FACTOR, 0f)
    }

    // ---- E-budget：两行总高预算 / 字号降档 / 线宽像素口径 ----

    @Test
    fun `两行放得下时 期望字号原样不下压`() {
        // 四边距各 6dp、线厚 1dp：12sp 总高 60.8dp；可用 80dp 足够。
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = 80f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
        )
        assertEquals(12f, size, 0f)
    }

    @Test
    fun `两行放不下时 按 1sp 步进降档到放得下的档位`() {
        // 12sp → 60.8dp > 59dp；11sp → 57.9dp ≤ 59dp，降一档即放得下。
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = 59f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
        )
        assertEquals(11f, size, 0f)
    }

    @Test
    fun `可用高度极小时 字号压到下限不越界`() {
        // 9sp 总高 52.1dp，仍大于 30dp；触底后返回下限 9sp，不再向下压。
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = 30f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
            minSp = 9f,
        )
        assertEquals(9f, size, 0f)
        assertTrue(size >= 9f)
    }

    @Test
    fun `可用高度为零 兜底返回字号下限`() {
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = 0f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
            minSp = 9f,
        )
        assertEquals(9f, size, 0f)
    }

    @Test
    fun `期望字号为零 兜底返回字号下限`() {
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 0f,
            availableHeightDp = 80f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
            minSp = 9f,
        )
        assertEquals(9f, size, 0f)
    }

    @Test
    fun `期望字号低于下限 原样返回不改写`() {
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 7f,
            availableHeightDp = 80f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
            minSp = 9f,
        )
        assertEquals(7f, size, 0f)
    }

    @Test
    fun `两行总高公式数值核对 12sp 四边距 6dp 线厚 1dp 等于 60·8dp`() {
        // 12 * 1.45 * 2 = 34.8；四边距 24；两条线 2；合计 60.8dp。
        val height = InkChromeMetrics.chromeRowsHeightDp(
            fontSizeSp = 12f,
            headerTopDp = 6f,
            headerBottomDp = 6f,
            footerTopDp = 6f,
            footerBottomDp = 6f,
            lineThicknessDp = 1f,
        )
        assertEquals(60.8f, height, 0.01f)
    }

    @Test
    fun `低 density 下 线宽兜底为 1 像素 hairline`() {
        // 0.75 density：1dp × 0.75 = 0.75px，max(1f, …) 兜底成 1px，不出现 0px 隐线。
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, 0.75f), 0f)
    }

    @Test
    fun `高 density 下 线宽按密度等比放大 不被压成固定 1px`() {
        assertEquals(3f, InkChromeMetrics.lineWidthPx(1f, 3f), 0f)
    }

    @Test
    fun `异常 density 下 线宽仍兜底为 1 像素`() {
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, 0f), 0f)
        assertEquals(1f, InkChromeMetrics.lineWidthPx(1f, -2f), 0f)
    }

    @Test
    fun `无挖孔时 cutout 为零 结果等于 systemBars`() {
        // 普通屏：displayCutout 各路为 0，行为与只取 systemBars 完全一致。
        val safe = InkChromeMetrics.safeInsetsDp(
            topSystemPx = 48,
            topCutoutPx = 0,
            bottomSystemPx = 48,
            bottomCutoutPx = 0,
            density = 2f,
        )
        assertEquals(24f, safe.first, 0f)
        assertEquals(24f, safe.second, 0f)
    }

    @Test
    fun `挖孔大于系统栏时 顶部底部都取 cutout`() {
        val safe = InkChromeMetrics.safeInsetsDp(
            topSystemPx = 24,
            topCutoutPx = 96,
            bottomSystemPx = 24,
            bottomCutoutPx = 60,
            density = 3f,
        )
        // 顶 = max(24, 96) = 96px / 3 = 32dp；底 = max(24, 60) = 60px / 3 = 20dp。
        assertEquals(32f, safe.first, 0f)
        assertEquals(20f, safe.second, 0f)
    }

    @Test
    fun `系统栏大于挖孔时 取系统栏`() {
        val safe = InkChromeMetrics.safeInsetsDp(
            topSystemPx = 72,
            topCutoutPx = 24,
            bottomSystemPx = 54,
            bottomCutoutPx = 18,
            density = 3f,
        )
        assertEquals(24f, safe.first, 0f)
        assertEquals(18f, safe.second, 0f)
    }

    @Test
    fun `两路 inset 全为零 落零 dp`() {
        val safe = InkChromeMetrics.safeInsetsDp(0, 0, 0, 0, 2f)
        assertEquals(0f, safe.first, 0f)
        assertEquals(0f, safe.second, 0f)
    }

    @Test
    fun `负 inset 先夹零 不产负边距`() {
        val safe = InkChromeMetrics.safeInsetsDp(
            topSystemPx = -10,
            topCutoutPx = -20,
            bottomSystemPx = -3,
            bottomCutoutPx = -7,
            density = 2f,
        )
        assertEquals(0f, safe.first, 0f)
        assertEquals(0f, safe.second, 0f)
    }

    @Test
    fun `density 零或负数 两路兜底落零 dp`() {
        val zeroDensity = InkChromeMetrics.safeInsetsDp(100, 100, 100, 100, 0f)
        assertEquals(0f, zeroDensity.first, 0f)
        assertEquals(0f, zeroDensity.second, 0f)
        val negDensity = InkChromeMetrics.safeInsetsDp(100, 100, 100, 100, -1f)
        assertEquals(0f, negDensity.first, 0f)
        assertEquals(0f, negDensity.second, 0f)
    }

    @Test
    fun `96px 除以 3 点零密度 得 32dp 换算精度`() {
        val safe = InkChromeMetrics.safeInsetsDp(
            topSystemPx = 0,
            topCutoutPx = 96,
            bottomSystemPx = 0,
            bottomCutoutPx = 0,
            density = 3.0f,
        )
        assertEquals(32f, safe.first, 0f)
        assertEquals(0f, safe.second, 0f)
    }

    @Test
    fun `insetMaxPx 两路取大 负值夹零`() {
        assertEquals(12, InkChromeMetrics.insetMaxPx(12, 8))
        assertEquals(9, InkChromeMetrics.insetMaxPx(-5, 9))
        assertEquals(0, InkChromeMetrics.insetMaxPx(-5, -9))
    }
}
