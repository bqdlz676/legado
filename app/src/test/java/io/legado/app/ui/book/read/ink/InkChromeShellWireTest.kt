package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W23 页眉页脚壳层接线纯函数单测（离线 JVM；不构造 Compose / Android 类型，
 * 视口宽 / 高、padding、字号、fontScale 均以浮点入参）。
 *
 * 覆盖两条验收锚：
 *  - 不降级口径：槽宽一律顶到 24dp 下限（clampedSlotWidths），任何屏幕尺寸下预截断都生效；
 *    12sp / 800dp 常规排版下 `fitStyleFor` 与
 *    `fitStyle` 逐值相同且返回同一实例；
 *  - 接线后收益：800dp 三槽等分净宽 256dp；240dp 极窄屏三槽退化到 69.33dp；
 *    fontScale=1.3 时 em 上限按 1/1.3 收缩；50sp / 400dp 新路径更早降档、旧路径不降档。
 *
 * 口径常量：行内左右 padding 默认各 16dp；上下边距页眉 6/6、页脚 6/66
 * （6dp 配置 + 60dp 底栏预留，同 W7-C 几何账本）；行高系数
 * [InkChromeMetrics.LINE_HEIGHT_FACTOR] = 1.45；两行总高 `rows(s) = 2.9·s + 86`。
 */
class InkChromeShellWireTest {

    private companion object {
        /** 默认行内左右 padding（dp）。 */
        const val PAD_LR = 16f

        /** 默认四边距：页眉上 / 下、页脚上各 6dp；页脚下 66dp（6dp + 60dp 底栏预留）。 */
        const val HEADER_TOP = 6f
        const val HEADER_BOTTOM = 6f
        const val FOOTER_TOP = 6f
        const val FOOTER_BOTTOM = 66f
    }

    // ---- 宽度分配：三槽等分、扣行内左右 padding ----

    @Test
    fun `800dp 屏 三槽等分 扣 16dp 左右 padding 每槽净宽 256dp`() {
        // net = 800 − 16 − 16 = 768dp；768 / 3 = 256dp/槽，三槽等宽。
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = 800f,
            leftPaddingDp = PAD_LR,
            rightPaddingDp = PAD_LR,
        )
        assertEquals(3, widths.size)
        widths.forEach { assertEquals(256f, it, 1e-3f) }
    }

    @Test
    fun `240dp 极窄屏 三槽退化到 69.33dp 仍等宽`() {
        // net = 240 − 32 = 208dp；208 / 3 = 69.333dp/槽；较 800dp 基线 256dp 明显收缩。
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = 240f,
            leftPaddingDp = PAD_LR,
            rightPaddingDp = PAD_LR,
        )
        assertEquals(3, widths.size)
        widths.forEach { assertEquals(208f / 3f, it, 1e-3f) }
        widths.forEach { assertTrue(it < 100f) }
    }

    @Test
    fun `行宽扣不掉左右 padding 净宽不足 各槽 0f 不产负宽`() {
        // 行宽 20dp、左右各 16dp → net = −12dp 夹 0；三槽均 0f。
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = 20f,
            leftPaddingDp = PAD_LR,
            rightPaddingDp = PAD_LR,
        )
        widths.forEach { assertEquals(0f, it, 1e-3f) }
    }

    @Test
    fun `NaN 行宽归一为 0f 不产 NaN 槽宽`() {
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = Float.NaN,
            leftPaddingDp = PAD_LR,
            rightPaddingDp = PAD_LR,
        )
        widths.forEach { assertTrue(it.isFinite() && it == 0f) }
    }

    @Test
    fun `负值 padding 夹 0 槽宽按满行宽等分`() {
        // 左右 padding 负值夹 0 → net = 800dp；800 / 3 = 266.667dp/槽。
        val widths = InkChromeLayout.rowSlotWidthsDp(
            rowWidthDp = 800f,
            leftPaddingDp = -16f,
            rightPaddingDp = -16f,
        )
        widths.forEach { assertEquals(800f / 3f, it, 1e-3f) }
    }

    @Test
    fun `页眉页脚两张表拼接 六槽顺序 012 345 与序号常量一致`() {
        val header = InkChromeLayout.rowSlotWidthsDp(800f, PAD_LR, PAD_LR)
        val footer = InkChromeLayout.rowSlotWidthsDp(800f, PAD_LR, PAD_LR)
        val table = header + footer
        assertEquals(6, table.size)
        // 下标与槽序号常量一一对应：页眉 0/1/2，页脚 3/4/5。
        assertEquals(InkChromeLayout.ORDINAL_HEADER_LEFT, 0)
        assertEquals(InkChromeLayout.ORDINAL_HEADER_MIDDLE, 1)
        assertEquals(InkChromeLayout.ORDINAL_HEADER_RIGHT, 2)
        assertEquals(InkChromeLayout.ORDINAL_FOOTER_LEFT, 3)
        assertEquals(InkChromeLayout.ORDINAL_FOOTER_MIDDLE, 4)
        assertEquals(InkChromeLayout.ORDINAL_FOOTER_RIGHT, 5)
        assertEquals(header[0], table[InkChromeLayout.ORDINAL_HEADER_LEFT], 1e-3f)
        assertEquals(header[1], table[InkChromeLayout.ORDINAL_HEADER_MIDDLE], 1e-3f)
        assertEquals(header[2], table[InkChromeLayout.ORDINAL_HEADER_RIGHT], 1e-3f)
        assertEquals(footer[0], table[InkChromeLayout.ORDINAL_FOOTER_LEFT], 1e-3f)
        assertEquals(footer[1], table[InkChromeLayout.ORDINAL_FOOTER_MIDDLE], 1e-3f)
        assertEquals(footer[2], table[InkChromeLayout.ORDINAL_FOOTER_RIGHT], 1e-3f)
    }

    // ---- 宽度表：可用性裁决仅作诊断；Shell 侧一律顶下限，不因不达标关掉截断 ----

    @Test
    fun `空宽度表 判不可用 回落旧路径`() {
        assertFalse(InkChromeLayout.widthTableUsable(emptyList()))
    }

    @Test
    fun `宽度表含 NaN 判不可用`() {
        val table = listOf(256f, Float.NaN, 256f, 256f, 256f, 256f)
        assertFalse(InkChromeLayout.widthTableUsable(table))
    }

    @Test
    fun `宽度表含正负 Inf 判不可用`() {
        val posInf = listOf(256f, Float.POSITIVE_INFINITY, 256f, 256f, 256f, 256f)
        val negInf = listOf(256f, 256f, Float.NEGATIVE_INFINITY, 256f, 256f, 256f)
        assertFalse(InkChromeLayout.widthTableUsable(posInf))
        assertFalse(InkChromeLayout.widthTableUsable(negInf))
    }

    @Test
    fun `宽度表含负值判不可用`() {
        val table = listOf(256f, -8f, 256f, 256f, 256f, 256f)
        assertFalse(InkChromeLayout.widthTableUsable(table))
    }

    @Test
    fun `槽宽低于 24dp 下限 尺寸不足 判不可用`() {
        // 96dp 屏：net = 96 − 32 = 64dp；64 / 3 = 21.33dp < MIN_SLOT_WIDTH_DP=24dp。
        val widths = InkChromeLayout.rowSlotWidthsDp(96f, PAD_LR, PAD_LR)
        val table = widths + widths
        assertFalse(InkChromeLayout.widthTableUsable(table))
    }

    @Test
    fun `长度不足六槽 判不可用`() {
        assertFalse(InkChromeLayout.widthTableUsable(listOf(256f, 256f, 256f)))
    }

    @Test
    fun `合法六槽表 判可用 各槽达下限`() {
        val table = listOf(256f, 256f, 256f, 256f, 256f, 256f)
        assertTrue(InkChromeLayout.widthTableUsable(table))
        table.forEach { assertTrue(it >= InkChromeLayout.MIN_SLOT_WIDTH_DP) }
    }

    @Test
    fun `窄屏槽宽顶到下限 预截断照常触发 不存在关掉截断的降级路径`() {
        // 96dp 屏：net = 96 − 32 = 64dp；64 / 3 = 21.33dp < 24dp 下限。
        // 旧口径是"判不可用 → 空表 → 关掉预截断（页眉可盖到正文）"，属能力降级，已删除；
        // 现口径：槽宽顶到 MIN_SLOT_WIDTH_DP，截断照样发生，只是截得更保守。
        val raw = InkChromeLayout.rowSlotWidthsDp(96f, PAD_LR, PAD_LR)
        val clamped = InkChromeLayout.clampedSlotWidths(raw)
        assertEquals(3, clamped.size)
        clamped.forEach { assertEquals(InkChromeLayout.MIN_SLOT_WIDTH_DP, it, 0f) }
        assertTrue(InkChromeLayout.widthTableUsable(clamped + clamped))

        val slotWidth = InkChromeLayout.slotWidthDpAt(clamped, InkChromeLayout.ORDINAL_HEADER_LEFT)
        assertEquals(InkChromeLayout.MIN_SLOT_WIDTH_DP, slotWidth ?: -1f, 0f)
        val truncated = InkChromeLayout.preTruncatedText(
            text = "一段较长的页眉文本",
            slotWidthDp = slotWidth,
            fontSizeSp = 12f,
            overflowEllipsis = true,
            fontScale = 1f,
        )
        assertTrue(truncated != null && truncated.length < "一段较长的页眉文本".length)
    }

    @Test
    fun `宽屏槽宽原样透传 不被上限压低`() {
        val raw = InkChromeLayout.rowSlotWidthsDp(1200f, PAD_LR, PAD_LR)
        val clamped = InkChromeLayout.clampedSlotWidths(raw)
        assertEquals(raw, clamped)
    }

    @Test
    fun `非有限槽宽顶到下限 而非整表作废`() {
        val bad = listOf(Float.NaN, Float.POSITIVE_INFINITY, -8f, 0f, Float.NEGATIVE_INFINITY, 256f)
        val clamped = InkChromeLayout.clampedSlotWidths(bad)
        assertEquals(6, clamped.size)
        assertEquals(InkChromeLayout.MIN_SLOT_WIDTH_DP, clamped[0], 0f)
        assertEquals(InkChromeLayout.MIN_SLOT_WIDTH_DP, clamped[2], 0f)
        assertEquals(256f, clamped[5], 0f)
    }

    // ---- 槽序与 ChromeSlotTexts 字段对齐（常量断言）----

    @Test
    fun `六槽序号与 InkChromeSix slots 顺序及 SlotTexts 字段一致`() {
        assertEquals(ChromeRegion.Header to ChromeSlot.Left, InkChromeSix.slots[InkChromeLayout.ORDINAL_HEADER_LEFT])
        assertEquals(ChromeRegion.Header to ChromeSlot.Middle, InkChromeSix.slots[InkChromeLayout.ORDINAL_HEADER_MIDDLE])
        assertEquals(ChromeRegion.Header to ChromeSlot.Right, InkChromeSix.slots[InkChromeLayout.ORDINAL_HEADER_RIGHT])
        assertEquals(ChromeRegion.Footer to ChromeSlot.Left, InkChromeSix.slots[InkChromeLayout.ORDINAL_FOOTER_LEFT])
        assertEquals(ChromeRegion.Footer to ChromeSlot.Middle, InkChromeSix.slots[InkChromeLayout.ORDINAL_FOOTER_MIDDLE])
        assertEquals(ChromeRegion.Footer to ChromeSlot.Right, InkChromeSix.slots[InkChromeLayout.ORDINAL_FOOTER_RIGHT])

        val texts = ChromeSlotTexts(
            headerLeft = "书名A",
            headerMiddle = "章节B",
            headerRight = "页眉右C",
            footerLeft = "页码D",
            footerMiddle = "进度E",
            footerRight = "剩余F",
        )
        assertEquals(texts.headerLeft, texts.text(ChromeRegion.Header, ChromeSlot.Left))
        assertEquals(texts.headerMiddle, texts.text(ChromeRegion.Header, ChromeSlot.Middle))
        assertEquals(texts.headerRight, texts.text(ChromeRegion.Header, ChromeSlot.Right))
        assertEquals(texts.footerLeft, texts.text(ChromeRegion.Footer, ChromeSlot.Left))
        assertEquals(texts.footerMiddle, texts.text(ChromeRegion.Footer, ChromeSlot.Middle))
        assertEquals(texts.footerRight, texts.text(ChromeRegion.Footer, ChromeSlot.Right))
    }

    // ---- fontScale 联动：em 上限按 1/fontScale 收缩 ----

    @Test
    fun `fontScale 1 时 40dp 槽宽 12sp 折算 3.33em`() {
        // maxEm = 40 / (12 · 1) = 3.333em。
        assertEquals(40f / 12f, InkChromeLayout.slotWidthEm(40f, 12f, 1f), 1e-3f)
    }

    @Test
    fun `fontScale 1.3 时 em 上限按 1/1.3 收缩到 2.56em`() {
        // maxEm = 40 / (12 · 1.3) = 2.564em；与 fontScale=1 的 3.333em 之比 = 1/1.3 ≈ 0.7692。
        val emScaled = InkChromeLayout.slotWidthEm(40f, 12f, 1.3f)
        val emBase = InkChromeLayout.slotWidthEm(40f, 12f, 1f)
        assertEquals(2.5641f, emScaled, 1e-3f)
        assertEquals(1f / 1.3f, emScaled / emBase, 1e-3f)
        assertTrue(emScaled < emBase)
    }

    @Test
    fun `fontScale 非正 折算 0em 不产负 em`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, 0f), 1e-3f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, -1.3f), 1e-3f)
    }

    // ---- 字号联动保底：fitStyleFor 等价锚 + 大字号更早降档 ----

    @Test
    fun `12sp 800dp fitStyleFor 与 fitStyle 逐值相同 同一实例 等价锚`() {
        // 12sp 派生保底 = bodyFloorDpFor(12) = 120f；available = 800 − 120 = 680dp；
        // rows(12) = 120.8dp ≤ 680dp，常规排版两路都原样返回入参同一实例。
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
        assertSame(style, current)
        assertSame(style, relieved)
        assertEquals(current.fontSizeSp, relieved.fontSizeSp, 0f)
        assertEquals(current.colorArgb, relieved.colorArgb)
        assertEquals(current.maxLines, relieved.maxLines)
        assertEquals(current.overflowEllipsis, relieved.overflowEllipsis)
    }

    @Test
    fun `50sp 400dp 旧路径不降档 新路径自适应保底更早降到 25sp`() {
        // 旧 fitStyle：保底固定 120dp，available = 400 − 120 = 280dp；
        // rows(50) = 2.9·50 + 86 = 231dp ≤ 280dp → 不降档，保持 50sp。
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

        // 新 fitStyleFor：保底 = bodyFloorDpFor(50) = 241.5dp；available = 158.5dp；
        // rows(50) = 231dp > 158.5 → 降档；rows(25) = 158.5dp ≤ 158.5，rows(26) = 161.4dp > 158.5 → 25sp。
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
        assertTrue(relieved.fontSizeSp >= 9f)
    }

    @Test
    fun `新路径降档只 copy 字号 颜色行数省略配置保留`() {
        val style = ChromeTextStyle(
            fontSizeSp = 50f,
            colorArgb = 0x445566,
            maxLines = 1,
            overflowEllipsis = false,
        )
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
        assertEquals(style.colorArgb, relieved.colorArgb)
        assertEquals(style.maxLines, relieved.maxLines)
        assertEquals(style.overflowEllipsis, relieved.overflowEllipsis)
    }
}
