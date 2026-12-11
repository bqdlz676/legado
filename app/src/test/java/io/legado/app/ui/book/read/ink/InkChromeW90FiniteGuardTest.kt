package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * W90 · NaN / ±Inf 透传硬化守卫单测（离线 JVM，不触 Compose / Android / 配置）。
 *
 * 背景：W73 台账第 2、3 条挂账——`coerceAtLeast(0f)` / `<= 0f` 守卫对 NaN 比较恒
 * false，NaN 原样透传；`Inf × 系数` 仍为 Inf。本件逐处钉住「非法输入落回既有默认值」：
 *  - 字号 / 边距 / 厚度：非有限值按既有夹零口径落 0f；
 *  - 安全区密度：非有限值按既有 ≤0 口径落 0f；
 *  - 槽宽 em：非有限值落既有非法槽口径 0f；
 *  - 降档裁决：非有限期望字号 / 可用高回落既有下限 floor（默认 9sp）。
 *
 * 正常值回归复用既有黄金值：两行总高 60.8dp、页眉线 y 26.4dp、页脚线 y 29.4dp。
 */
class InkChromeW90FiniteGuardTest {

    private companion object {
        const val PAD = 6f
    }

    // ---- 守卫：Metrics 安全区密度 ----

    @Test
    fun `density 为 NaN px 换算兜底零 dp`() {
        // 改前：NaN <= 0f 为 false → px / NaN = NaN 透传；改后：非有限落 0f。
        assertEquals(0f, InkChromeMetrics.dpToSafeDp(100, Float.NaN), 0f)
    }

    @Test
    fun `density 为 +Inf px 换算兜底零 dp`() {
        // 改前：+Inf <= 0f 为 false → px / Inf = ±0；改后：非有限同兜底 0f。
        assertEquals(0f, InkChromeMetrics.dpToSafeDp(100, Float.POSITIVE_INFINITY), 0f)
    }

    @Test
    fun `safeInsetsDp density 为 NaN 两路兜底零 dp`() {
        // 改前：入口 density <= 0f 未拦下 NaN，委派 dpToSafeDp 出 NaN pair；改后落 (0, 0)。
        val safe = InkChromeMetrics.safeInsetsDp(100, 100, 100, 100, Float.NaN)
        assertEquals(0f, safe.first, 0f)
        assertEquals(0f, safe.second, 0f)
    }

    @Test
    fun `safeInsetsDp density 为 +Inf 两路兜底零 dp`() {
        val safe = InkChromeMetrics.safeInsetsDp(100, 100, 100, 100, Float.POSITIVE_INFINITY)
        assertEquals(0f, safe.first, 0f)
        assertEquals(0f, safe.second, 0f)
    }

    // ---- 守卫：Metrics 装饰线 y ----

    @Test
    fun `页眉线字号 NaN 落既有兜底 1f`() {
        // 改前：NaN.coerceAtLeast(0f) 仍 NaN → 行高 NaN → y NaN 透传；改后字号按 0f 计，
        // textHeight=0、top=0、bottom=0，y 兜底到 MIN_LINE_Y_DP=1f。
        val y = InkChromeMetrics.headerLineYDp(topDp = 0, fontSizeSp = Float.NaN, bottomDp = 0)
        assertEquals(1f, y, 0.01f)
    }

    @Test
    fun `页眉线字号 +Inf 落既有兜底 1f`() {
        // 改前：Inf × 1.45 = Inf → y Inf 透传；改后字号按 0f 计，y = 1f。
        val y = InkChromeMetrics.headerLineYDp(topDp = 0, fontSizeSp = Float.POSITIVE_INFINITY, bottomDp = 0)
        assertEquals(1f, y, 0.01f)
    }

    @Test
    fun `页脚线字号 NaN 落既有兜底 6f`() {
        // 改前：NaN 行高透传 NaN；改后字号按 0f 计，y = 0 + 0 + FOOTER_LINE_GAP 6 = 6f。
        val y = InkChromeMetrics.footerLineYDp(fontSizeSp = Float.NaN, bottomDp = 0)
        assertEquals(6f, y, 0.01f)
    }

    @Test
    fun `页脚线字号 +Inf 落既有兜底 6f`() {
        val y = InkChromeMetrics.footerLineYDp(fontSizeSp = Float.POSITIVE_INFINITY, bottomDp = 0)
        assertEquals(6f, y, 0.01f)
    }

    // ---- 守卫：Metrics 两行总高 ----

    @Test
    fun `两行总高字号 NaN 按零字号归一口径`() {
        // 改前：NaN 字号经 coerceAtLeast 仍 NaN，总高 NaN 透传；改后字号 0：
        // textHeight=0、四边距 24、两线 2 → 26f。
        val height = InkChromeMetrics.chromeRowsHeightDp(
            fontSizeSp = Float.NaN,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(26f, height, 0.01f)
    }

    @Test
    fun `两行总高字号 +Inf 按零字号归一口径`() {
        val height = InkChromeMetrics.chromeRowsHeightDp(
            fontSizeSp = Float.POSITIVE_INFINITY,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(26f, height, 0.01f)
    }

    @Test
    fun `两行总高边距 NaN 该向夹零 其余口径不变`() {
        // 页眉上边距 NaN 按 0f：textHeight=34.8（12×1.45×2）、其余三边距 18、两线 2 → 54.8f。
        val height = InkChromeMetrics.chromeRowsHeightDp(
            fontSizeSp = 12f,
            headerTopDp = Float.NaN, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(54.8f, height, 0.01f)
    }

    // ---- 守卫：Metrics 字号降档 ----

    @Test
    fun `降档期望字号 NaN 回落字号下限 9sp`() {
        // 改前：NaN 绕过 <=0 兜底进循环，最终回 floor；改后入口即落既有兜底分支 floor=9f。
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = Float.NaN,
            availableHeightDp = 80f,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(9f, size, 0f)
    }

    @Test
    fun `降档期望字号 +Inf 不进入死循环 回落 9sp`() {
        // 改前：Inf 逐次减 1sp 仍为 Inf，while 永不触底；改后入口落兜底分支 9f。
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = Float.POSITIVE_INFINITY,
            availableHeightDp = 80f,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(9f, size, 0f)
    }

    @Test
    fun `降档可用高度 NaN 回落字号下限 9sp`() {
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = Float.NaN,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(9f, size, 0f)
    }

    // ---- 守卫：Budget 可用高度 ----

    @Test
    fun `fitStyle 视口高 NaN 预算归零 降档到 9sp`() {
        // 改前：available = NaN − 120 − 0 = NaN，coerceAtLeast 归一不掉；改后视口高按 0f，
        // available=0，两行总高 60.8 > 0，降档触底 9sp。
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = Float.NaN,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(9f, result.fontSizeSp, 0f)
    }

    @Test
    fun `fitStyle 保底高 +Inf 预算归零 降档到 9sp`() {
        // 800 − Inf − 0 = -Inf，夹 0；改后保底高按 0f 口径，available=0，触底 9sp。
        val style = ChromeTextStyle(fontSizeSp = 12f)
        val result = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 800f,
            bodyMinHeightDp = Float.POSITIVE_INFINITY,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(9f, result.fontSizeSp, 0f)
    }

    // ---- 守卫：TextWidth 槽宽 em ----

    @Test
    fun `槽宽 NaN 换算回落 0em`() {
        // 改前：NaN <= 0f 为 false 绕过守卫，NaN / 有限 = NaN em 透传；改后落 0f。
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(Float.NaN, 12f, 1f), 0f)
    }

    @Test
    fun `字号 NaN 槽宽换算回落 0em`() {
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(40f, Float.NaN, 1f), 0f)
    }

    @Test
    fun `槽宽 +Inf 换算回落 0em`() {
        // 改前：Inf / 有限 = +Inf em 透传；改后落 0f。
        assertEquals(0f, InkChromeTextWidth.slotWidthEm(Float.POSITIVE_INFINITY, 12f, 1f), 0f)
    }

    // ---- 正常值回归：既有黄金值逐值不变 ----

    @Test
    fun `回归 两行总高 12sp 四边距 6dp 线厚 1dp 等于 60·8dp`() {
        val height = InkChromeMetrics.chromeRowsHeightDp(
            fontSizeSp = 12f,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
            lineThicknessDp = 1f,
        )
        assertEquals(60.8f, height, 0.01f)
    }

    @Test
    fun `回归 页眉线 y 12sp 6dp 边距等于 26·4dp`() {
        val y = InkChromeMetrics.headerLineYDp(topDp = 6, fontSizeSp = 12f, bottomDp = 6)
        assertEquals(26.4f, y, 0.01f)
    }

    @Test
    fun `回归 页脚线 y 12sp 6dp 边距等于 29·4dp`() {
        val y = InkChromeMetrics.footerLineYDp(fontSizeSp = 12f, bottomDp = 6)
        assertEquals(29.4f, y, 0.01f)
    }

    @Test
    fun `回归 槽宽 40dp 12sp 倍率 1 等于 3·333em`() {
        assertEquals(40f / 12f, InkChromeTextWidth.slotWidthEm(40f, 12f, 1f), 1e-3f)
    }

    @Test
    fun `回归 48px 除以 2 点密度 得 24dp`() {
        assertEquals(24f, InkChromeMetrics.dpToSafeDp(48, 2f), 0f)
    }

    @Test
    fun `回归 放得下时期望字号原样不下压`() {
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = 80f,
            headerTopDp = PAD, headerBottomDp = PAD,
            footerTopDp = PAD, footerBottomDp = PAD,
        )
        assertEquals(12f, size, 0f)
    }
}
