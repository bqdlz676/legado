package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉 / 页脚装饰分隔线规格单测（离线 JVM，不触 Android / Compose / ReadBookConfig / ReadTipConfig）。
 *
 * 覆盖：开关四种组合、分隔线色 -1 / 0 / 自定义 ARGB 归一、行不可见时对应线不出、
 * 厚度与横向内缩默认值。Composable 绘制路径不在本件执行（按红线不跑 Gradle）。
 *
 * patch245 追加：像素口径纯函数 [safeThicknessPx] / [clampLineY] / [shouldDrawLine]
 * 的离线单测；不引 Canvas / DrawScope / Android 类型。
 */
class InkChromeDividerTest {

    @Test
    fun `两条线开关都开且两行可见 页眉页脚线都可见`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = true,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = true,
        )
        assertTrue(spec.headerLineVisible)
        assertTrue(spec.footerLineVisible)
    }

    @Test
    fun `页眉线开关关闭 仅页脚线可见`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = false,
            showFooterLine = true,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = true,
        )
        assertFalse(spec.headerLineVisible)
        assertTrue(spec.footerLineVisible)
    }

    @Test
    fun `页脚线开关关闭 仅页眉线可见`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = false,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = true,
        )
        assertTrue(spec.headerLineVisible)
        assertFalse(spec.footerLineVisible)
    }

    @Test
    fun `两条线开关都关 页眉页脚线都不可见`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = false,
            showFooterLine = false,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = true,
        )
        assertFalse(spec.headerLineVisible)
        assertFalse(spec.footerLineVisible)
    }

    @Test
    fun `分隔线色为负一 归一为默认 colorArgb 零`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = true,
            tipDividerColor = -1,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(0, spec.colorArgb)
    }

    @Test
    fun `分隔线色为零 归一为默认 colorArgb 零`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = true,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(0, spec.colorArgb)
    }

    @Test
    fun `自定义 ARGB 颜色原样透传 不归一`() {
        val custom = 0xFF5C4F3A.toInt()
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = false,
            tipDividerColor = custom,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(custom, spec.colorArgb)
    }

    @Test
    fun `页眉行不可见 即使开关开着页眉线也不可见`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = true,
            tipDividerColor = 0,
            headerVisible = false,
            footerVisible = true,
        )
        assertFalse(spec.headerLineVisible)
        assertTrue(spec.footerLineVisible)
    }

    @Test
    fun `页脚行不可见 即使开关开着页脚线也不可见`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = true,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = false,
        )
        assertTrue(spec.headerLineVisible)
        assertFalse(spec.footerLineVisible)
    }

    @Test
    fun `厚度与横向内缩取默认值 一dp 十六dp`() {
        val spec = InkChromeDividers.spec(
            showHeaderLine = true,
            showFooterLine = true,
            tipDividerColor = 0,
            headerVisible = true,
            footerVisible = true,
        )
        assertEquals(LINE_THICKNESS_DP, spec.thicknessDp, 0f)
        assertEquals(LINE_HORIZONTAL_INSET_DP, spec.horizontalInsetDp, 0f)
        assertEquals(1f, spec.thicknessDp, 0f)
        assertEquals(16f, spec.horizontalInsetDp, 0f)
    }

    // ---- patch245 像素口径纯函数 ----

    @Test
    fun `低 density 零点七五 下一dp 线宽兜底为一像素`() {
        assertEquals(1f, safeThicknessPx(thicknessDp = 1f, density = 0.75f), 0f)
    }

    @Test
    fun `中 density 一点零 下一dp 线宽等于一像素`() {
        assertEquals(1f, safeThicknessPx(thicknessDp = 1f, density = 1f), 0f)
    }

    @Test
    fun `高 density 三点零 下一dp 线宽按密度放大为三像素 不被压成一像素`() {
        assertEquals(3f, safeThicknessPx(thicknessDp = 1f, density = 3f), 0f)
    }

    @Test
    fun `线厚 dp 为零 兜底为一像素 hairline 不画零宽线`() {
        assertEquals(1f, safeThicknessPx(thicknessDp = 0f, density = 2f), 0f)
    }

    @Test
    fun `density 为零或负数 线宽兜底为一像素`() {
        assertEquals(1f, safeThicknessPx(thicknessDp = 1f, density = 0f), 0f)
        assertEquals(1f, safeThicknessPx(thicknessDp = 1f, density = -1f), 0f)
    }

    @Test
    fun `线位越上界 夹回下界零像素`() {
        assertEquals(0f, clampLineY(yPx = -5f, minPx = 0f, maxPx = 100f), 0f)
    }

    @Test
    fun `线位越下界 夹回上界容器高像素`() {
        assertEquals(100f, clampLineY(yPx = 120f, minPx = 0f, maxPx = 100f), 0f)
    }

    @Test
    fun `线位在区间内 原样返回不改动`() {
        assertEquals(40f, clampLineY(yPx = 40f, minPx = 0f, maxPx = 100f), 0f)
    }

    @Test
    fun `区间上界小于下界 非法区间返回到下界值`() {
        assertEquals(10f, clampLineY(yPx = 5f, minPx = 10f, maxPx = 4f), 0f)
    }

    @Test
    fun `显式全透明 alpha 零线 即使开关开也不画`() {
        val transparent = 0x00FF5C4F.toInt()
        val spec = ChromeDividerSpec(
            headerLineVisible = true,
            footerLineVisible = true,
            colorArgb = transparent,
        )
        assertFalse(shouldDrawLine(spec, isHeader = true))
        assertFalse(shouldDrawLine(spec, isHeader = false))
    }

    @Test
    fun `alpha 非零且开关开 页眉页脚线都画`() {
        val opaque = 0xFF5C4F3A.toInt()
        val spec = ChromeDividerSpec(
            headerLineVisible = true,
            footerLineVisible = true,
            colorArgb = opaque,
        )
        assertTrue(shouldDrawLine(spec, isHeader = true))
        assertTrue(shouldDrawLine(spec, isHeader = false))
    }

    @Test
    fun `开关关闭 即使线色 alpha 非零也不画`() {
        val opaque = 0xFF5C4F3A.toInt()
        val spec = ChromeDividerSpec(
            headerLineVisible = false,
            footerLineVisible = false,
            colorArgb = opaque,
        )
        assertFalse(shouldDrawLine(spec, isHeader = true))
        assertFalse(shouldDrawLine(spec, isHeader = false))
    }

    @Test
    fun `默认哨兵色 colorArgb 零 开关开则画 不走全透明剔除`() {
        val spec = ChromeDividerSpec(
            headerLineVisible = true,
            footerLineVisible = false,
            colorArgb = 0,
        )
        assertTrue(shouldDrawLine(spec, isHeader = true))
        assertFalse(shouldDrawLine(spec, isHeader = false))
    }
}
