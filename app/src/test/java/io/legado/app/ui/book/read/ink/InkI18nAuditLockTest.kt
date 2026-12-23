package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * i18n / 魔法数字审计锁行为单测（纯 JVM，离线；不触 Android / Compose / ReadBook / 配置）。
 *
 * 本批只做常量抽取，不改任何运行口径：下列用例把抽取前的字面量取值与既有纯函数行为锁住，
 * 防止常量重命名 / 误调值导致页眉页脚几何、预算降档、电池图标口径漂移。
 *
 * 锚点：
 *  - 收起态底栏预留 = 4f 金线（[InkChromeMetrics.COLLAPSED_BAR_HEIGHT_DP]）；
 *  - 槽位字号触底 = 9sp（[InkChromeMetrics.MIN_CHROME_FONT_SP]）；
 *  - 正文保底行数 3、行距附加 12dp（[InkChromeBudget.BODY_FALLBACK_LINES] /
 *    [InkChromeBudget.BODY_LINE_SPACING_DP]）；
 *  - 电池外壳 / 凸起比例 1.7 / 0.22 / 0.42（[BODY_WIDTH_RATIO] /
 *    [NUB_WIDTH_RATIO] / [NUB_HEIGHT_RATIO]）；
 *  - 数字阈值 20dp、字号比 0.6（既有常量，复核未被本批改动）。
 */
class InkI18nAuditLockTest {

    // ---- 底栏避让：收起态金线高度 ----

    @Test
    fun `收起态默认预留高度 等于 金线常量 4dp`() {
        assertEquals(4f, InkChromeMetrics.COLLAPSED_BAR_HEIGHT_DP, 0f)
        val reserve = InkChromeMetrics.chromeBottomReserveDp(
            barVisible = false,
            barHeightDp = 60f,
        )
        assertEquals(4f, reserve, 0f)
    }

    @Test
    fun `展开态预留仍取传入底栏高度 不走金线常量`() {
        val reserve = InkChromeMetrics.chromeBottomReserveDp(
            barVisible = true,
            barHeightDp = 60f,
        )
        assertEquals(60f, reserve, 0f)
    }

    // ---- 字号降档触底下限 ----

    @Test
    fun `触底字号常量为 9sp 零余量时降档落 9sp`() {
        assertEquals(9f, InkChromeMetrics.MIN_CHROME_FONT_SP, 0f)
        val size = InkChromeMetrics.fitFontSizeSp(
            preferredSp = 12f,
            availableHeightDp = 0f,
            headerTopDp = 0f,
            headerBottomDp = 0f,
            footerTopDp = 0f,
            footerBottomDp = 0f,
        )
        assertEquals(9f, size, 0.0001f)
    }

    // ---- 正文保底高：行数 / 行距常量保留原口径 ----

    @Test
    fun `保底行数与行距附加常量取值不变`() {
        assertEquals(3, InkChromeBudget.BODY_FALLBACK_LINES)
        assertEquals(12f, InkChromeBudget.BODY_LINE_SPACING_DP, 0f)
    }

    @Test
    fun `小字号保底仍落固定 120dp 保底高`() {
        assertEquals(120f, InkChromeBudget.bodyFloorDpFor(fontSizeSp = 12f), 0.0001f)
        assertEquals(120f, InkChromeBudget.bodyFloorDpFor(fontSizeSp = 20f), 0.0001f)
    }

    // ---- 电池图标几何比例 ----

    @Test
    fun `电池外壳与凸起比例常量保留原值`() {
        assertEquals(1.7f, BODY_WIDTH_RATIO, 0f)
        assertEquals(0.22f, NUB_WIDTH_RATIO, 0f)
        assertEquals(0.42f, NUB_HEIGHT_RATIO, 0f)
    }

    @Test
    fun `电池规格解析与填充比口径不变`() {
        val spec = batteryIconSpec(85)
        requireNotNull(spec)
        assertEquals(85, spec.percent)
        assertEquals(0.85f, spec.fillRatio, 0.0001f)
        assertFalse(spec.showBolt)
    }

    @Test
    fun `内嵌数字阈值与字号比既有常量未变`() {
        assertEquals(20f, BATTERY_MIN_TEXT_HEIGHT_DP, 0f)
        assertEquals(0.6f, BATTERY_TEXT_FONT_SCALE, 0f)

        val tall = batteryIconSpec(72, showText = true)
        requireNotNull(tall)
        assertTrue(batteryIconTextVisible(tall, 20f))
        assertFalse(batteryIconTextVisible(tall, 19f))
    }
}
