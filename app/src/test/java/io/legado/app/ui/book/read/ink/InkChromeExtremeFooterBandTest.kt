package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页脚两态 × 底栏显示 / 收起 的几何边界纯函数单测（离线 JVM，无密度 / 方向 / 时钟依赖）。
 *
 * 几何口径（同 H22 / 行为规格账本）：
 *  - 底栏展开预留 60dp，收起预留 4dp 金线；页脚下边距 = 配置底距 6dp + 安全底距 0dp
 *    + 底栏预留：展开 66dp，收起 10dp。
 *  - 12sp 行高 = 12 × 1.45 = 17.4dp；页脚文字带 = 上 6dp + 行高 17.4dp + 下 6dp = 29.4dp。
 *  - 展开态可见带 [66dp, 95.4dp]；收起态 [10dp, 39.4dp]；展开起点 66dp 高于底栏上沿 60dp，
 *    留 6dp 间隙，页脚装饰线 y = 66 + 17.4 + 6 = 89.4dp。
 *  - 页脚可见性只看页脚模式与槽内有字 / 章就绪，不受底栏预留态影响；隐藏模式有字仍不可见。
 */
class InkChromeExtremeFooterBandTest {

    private companion object {
        const val CONFIGURED_BOTTOM = 6f
        const val SAFE_BOTTOM = 0f
        const val BAR_HEIGHT = 60f
        const val COLLAPSED_LINE = 4f
        const val BODY_FONT_SP = 12f
    }

    @Test
    fun `底栏展开 预留 60dp 页脚下边距 66dp 起点高于底栏上沿 留 6dp 间隙`() {
        val reserve = InkChromeMetrics.chromeBottomReserveDp(barVisible = true, barHeightDp = BAR_HEIGHT)
        assertEquals(BAR_HEIGHT, reserve, 0f)
        val margin = InkChromeMetrics.footerBottomWithBarDp(
            configuredBottomDp = CONFIGURED_BOTTOM,
            safeBottomDp = SAFE_BOTTOM,
            reserveDp = reserve,
        )
        assertEquals(66f, margin, 1e-4f)
        assertTrue(margin >= BAR_HEIGHT)
        assertEquals(6f, margin - BAR_HEIGHT, 1e-4f)
    }

    @Test
    fun `底栏收起 预留 4dp 金线 页脚下边距 10dp 不被展开 60dp 覆盖`() {
        val reserve = InkChromeMetrics.chromeBottomReserveDp(
            barVisible = false,
            barHeightDp = BAR_HEIGHT,
            collapsedDp = COLLAPSED_LINE,
        )
        assertEquals(COLLAPSED_LINE, reserve, 0f)
        val margin = InkChromeMetrics.footerBottomWithBarDp(
            configuredBottomDp = CONFIGURED_BOTTOM,
            safeBottomDp = SAFE_BOTTOM,
            reserveDp = reserve,
        )
        assertEquals(10f, margin, 1e-4f)
        assertNotEquals(66f, margin, 1e-4f)
    }

    @Test
    fun `展开态 12sp 可见带区间 66 到 95.4dp 上界带 delta 钉住`() {
        val bottomDp = 66f
        val textHeight = BODY_FONT_SP * InkChromeMetrics.LINE_HEIGHT_FACTOR
        val bandHeight = 6f + textHeight + 6f
        assertEquals(17.4f, textHeight, 1e-4f)
        assertEquals(29.4f, bandHeight, 1e-4f)
        val upperDp = bottomDp + bandHeight
        assertEquals(95.4f, upperDp, 1e-3f)
        assertTrue(upperDp >= bottomDp)
    }

    @Test
    fun `收起态 12sp 可见带区间 10 到 39.4dp`() {
        val bottomDp = 10f
        val bandHeight = 6f + BODY_FONT_SP * InkChromeMetrics.LINE_HEIGHT_FACTOR + 6f
        val upperDp = bottomDp + bandHeight
        assertEquals(39.4f, upperDp, 1e-3f)
        assertTrue(upperDp >= bottomDp)
    }

    @Test
    fun `展开态页脚装饰线距底 89.4dp 落在文字带内 不为零不为负`() {
        val lineY = InkChromeMetrics.footerLineYDp(fontSizeSp = BODY_FONT_SP, bottomDp = 66f)
        assertEquals(89.4f, lineY, 1e-3f)
        assertTrue(lineY >= 1f)
    }

    @Test
    fun `页脚隐藏模式 章就绪有字 行仍不可见`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{时间}",
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings,
            ReaderInfoValues(time = "08:30"),
            headerMode = HeaderMode.SHOW,
            footerMode = FooterMode.HIDE,
            statusBarVisible = false,
            chapterReady = true,
        )
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `页脚显示模式 章就绪有字 行可见 隐藏口径对照`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{时间}",
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val values = ReaderInfoValues(time = "08:30")
        val shown = InkChromeSix.assemble(
            bindings, values,
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertTrue(shown.footerVisible)

        val hidden = InkChromeSix.assemble(
            bindings, values,
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.HIDE,
            statusBarVisible = false, chapterReady = true,
        )
        assertFalse(hidden.footerVisible)
    }
}
