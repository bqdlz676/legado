package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W20 大字号 / 小屏预算缓解纯函数单测（离线 JVM；不构造 Compose / Android 类型）。
 *
 * 覆盖两组口径：
 *  - [InkChromeBudget.bodyFloorDpFor]：正文保底高随字号放大；12/20sp 仍落固定保底
 *    120f（现状不变），30/50sp 按公式抬升；minLines / lineSpacingDp 可调；
 *    NaN / ±Inf / 负值夹 0 回落 floorDp。
 *  - [InkChromeBudget.fitStyleFor]：把派生保底高喂给既有 [InkChromeBudget.fitStyle]
 *    同一套降档流程；400dp / 50sp 下比现行 [InkChromeBudget.fitStyle] 更早降档，
 *    降档后字号 ≥ 9sp；字号没变返回同一实例；800dp / 12sp 与现状逐值一致（回归锚）。
 *
 * 口径常量：[InkChromeBudget.BODY_MIN_HEIGHT_DP] = 120dp；
 * 行高系数 [InkChromeMetrics.LINE_HEIGHT_FACTOR] = 1.45；默认四边距各 6dp、线厚 1dp；
 * 页脚下边距含底栏 60dp 预留（footerBottom = 6 + 60 = 66dp），与几何账本口径一致。
 * 两行总高 `rows(s) = 2.9·s + 86`（66dp 页脚下边距口径）。
 *
 * 标注：本波次只是预算口径缓解——降档让浮层行带变薄，不消除浮层与正文首行带的叠压
 * （H23 跨线未修，见交付桶《未闭合.md》）。
 */
class InkChromeBudgetBigFontTest {

    private companion object {
        /** 默认四边距：页眉上 / 下、页脚上各 6dp；页脚下 66dp（6dp 配置 + 60dp 底栏预留）。 */
        const val HEADER_TOP = 6f
        const val HEADER_BOTTOM = 6f
        const val FOOTER_TOP = 6f
        const val FOOTER_BOTTOM = 66f
    }

    // ---- bodyFloorDpFor：保底高随字号放大 ----

    @Test
    fun `12sp 保底高回落 120f 现状不变`() {
        // raw = 12×1.45×3 + 12×2 = 76.2；max(120, 76.2) = 120f，与固定保底一致。
        val floor = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 12f)
        assertEquals(InkChromeBudget.BODY_MIN_HEIGHT_DP, floor, 0f)
    }

    @Test
    fun `20sp 保底高仍落 120f`() {
        // raw = 20×1.45×3 + 24 = 111；max(120, 111) = 120f，未超固定保底。
        val floor = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 20f)
        assertEquals(120f, floor, 0f)
    }

    @Test
    fun `30sp 保底高 154·5f`() {
        // raw = 30×1.45×3 + 12×2 = 130.5 + 24 = 154.5f；超保底，按公式抬升。
        val floor = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 30f)
        assertEquals(154.5f, floor, 0f)
    }

    @Test
    fun `50sp 保底高 241·5f`() {
        // raw = 50×1.45×3 + 12×2 = 217.5 + 24 = 241.5f；超保底，按公式抬升。
        val floor = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 50f)
        assertEquals(241.5f, floor, 0f)
    }

    @Test
    fun `minLines 放大 保底高随行数上升 行数减少落回保底`() {
        // 30sp / 5 行：raw = 30×1.45×5 + 12×4 = 217.5 + 48 = 265.5f。
        val fiveLines = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 30f, minLines = 5)
        assertEquals(265.5f, fiveLines, 0f)
        // 30sp / 2 行：raw = 30×1.45×2 + 12×1 = 87 + 12 = 99；max(120, 99) = 120f。
        val twoLines = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 30f, minLines = 2)
        assertEquals(120f, twoLines, 0f)
    }

    @Test
    fun `lineSpacingDp 变化 行距附加进保底`() {
        // 30sp / 3 行 / 行距 0：raw = 130.5 + 0 = 130.5f。
        val noSpacing = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 30f, lineSpacingDp = 0f)
        assertEquals(130.5f, noSpacing, 0f)
        // 30sp / 3 行 / 行距 24dp：raw = 130.5 + 24×2 = 178.5f。
        val wideSpacing = InkChromeBudget.bodyFloorDpFor(fontSizeSp = 30f, lineSpacingDp = 24f)
        assertEquals(178.5f, wideSpacing, 0f)
    }

    @Test
    fun `NaN 字号 回落 floorDp`() {
        val fallback = InkChromeBudget.bodyFloorDpFor(fontSizeSp = Float.NaN)
        assertEquals(InkChromeBudget.BODY_MIN_HEIGHT_DP, fallback, 0f)
        // 显式覆盖 floorDp：非法字号回落该保底值，不产负 / NaN 保底。
        val custom = InkChromeBudget.bodyFloorDpFor(fontSizeSp = Float.NaN, floorDp = 100f)
        assertEquals(100f, custom, 0f)
    }

    @Test
    fun `正负 Inf 字号 回落 floorDp`() {
        val posInf = InkChromeBudget.bodyFloorDpFor(fontSizeSp = Float.POSITIVE_INFINITY)
        assertEquals(120f, posInf, 0f)
        val negInf = InkChromeBudget.bodyFloorDpFor(fontSizeSp = Float.NEGATIVE_INFINITY)
        assertEquals(120f, negInf, 0f)
    }

    @Test
    fun `负值字号 回落 floorDp`() {
        val negative = InkChromeBudget.bodyFloorDpFor(fontSizeSp = -12f)
        assertEquals(120f, negative, 0f)
    }

    @Test
    fun `非法保底高 floorDp 回落 BODY_MIN_HEIGHT`() {
        // floorDp 为 NaN：再回落固定保底 120f，不沿用非法值。
        val badFloor = InkChromeBudget.bodyFloorDpFor(
            fontSizeSp = 30f,
            floorDp = Float.NaN,
        )
        assertEquals(InkChromeBudget.BODY_MIN_HEIGHT_DP, badFloor, 0f)
    }

    // ---- fitStyleFor：复用同一降档流程，更早收紧预算 ----

    @Test
    fun `400dp 50sp fitStyleFor 比 fitStyle 更早降档`() {
        // 现行 fitStyle：available = 400 − 120 = 280dp；rows(50) = 231dp ≤ 280 → 不降档。
        val style = ChromeTextStyle(fontSizeSp = 50f)
        val current = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 400f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(50f, current.fontSizeSp, 0f)

        // 缓解 fitStyleFor：保底 = bodyFloorDpFor(50) = 241.5dp；available = 158.5dp；
        // rows(50) = 231 > 158.5 → 进入降档；rows(25) = 158.5 ≤ 158.5 → 25sp。
        val relieved = InkChromeBudget.fitStyleFor(
            fontSizeSp = 50f,
            preferred = style,
            viewHeightDp = 400f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(25f, relieved.fontSizeSp, 0f)
        assertTrue(relieved.fontSizeSp < current.fontSizeSp)
        assertTrue(relieved.fontSizeSp < 50f)
    }

    @Test
    fun `降档后字号不低于 9sp`() {
        // 100dp 超小屏 / 50sp：保底 241.5dp > 视口高，available 夹 0；
        // fitFontSizeSp 对 ≤0 余量回落 minSp=9sp，不越界、不产负字号。
        val style = ChromeTextStyle(fontSizeSp = 50f)
        val result = InkChromeBudget.fitStyleFor(
            fontSizeSp = 50f,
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
    fun `等价性 字号没变返回同一实例`() {
        // 800dp / 12sp：保底 120dp、available 680dp；rows(12) = 120.8 ≤ 680 → 常规排版，
        // fitStyleFor 与 fitStyle 等价：字号没变直接返回入参同一实例，不新建 copy。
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
    fun `800dp 12sp 与现状逐值一致 回归锚`() {
        // 12sp 派生保底 = 120f，与固定保底一致；新旧两路在常规屏 / 常规字号下
        // 字号、颜色、行数、省略配置逐值相同，Shell 侧行为 0 变化。
        val style = ChromeTextStyle(
            fontSizeSp = 12f,
            colorArgb = 0x112233,
            maxLines = 1,
            overflowEllipsis = false,
        )
        val current = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 800f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        val relieved = InkChromeBudget.fitStyleFor(
            fontSizeSp = 12f,
            preferred = style,
            viewHeightDp = 800f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(current.fontSizeSp, relieved.fontSizeSp, 0f)
        assertEquals(current.colorArgb, relieved.colorArgb)
        assertEquals(current.maxLines, relieved.maxLines)
        assertEquals(current.overflowEllipsis, relieved.overflowEllipsis)
    }

    @Test
    fun `确有下压只 copy 字号 颜色行数省略配置保留`() {
        val style = ChromeTextStyle(
            fontSizeSp = 50f,
            colorArgb = 0x445566,
            maxLines = 1,
            overflowEllipsis = false,
        )
        val result = InkChromeBudget.fitStyleFor(
            fontSizeSp = 50f,
            preferred = style,
            viewHeightDp = 400f,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(25f, result.fontSizeSp, 0f)
        assertEquals(style.colorArgb, result.colorArgb)
        assertEquals(style.maxLines, result.maxLines)
        assertEquals(style.overflowEllipsis, result.overflowEllipsis)
    }
}
