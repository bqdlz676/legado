package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回退档演练单测（patch252-w52-fallback，离线 JVM，不触 Android / ReadTipConfig /
 * ReadBook / Compose）。
 *
 * 目的：把主桶每一个「一行就能退」的回退档用具体值钉住——退之前看到什么、退之后
 * 看到什么、退之后不崩、不出负值 / NaN。任何人改一行回退，跑本件即可知道屏上
 * 会变成什么。覆盖六档（file:line 见《回退手册.md》）：
 *
 *  - A. [InkChromeSix.assemble] 的 `gateHeaderProgress`（默认 true → 退 false）；
 *  - B. [InkChromeSix.assemble] 的 `gateFooterProgress`（默认 true → 退 false）；
 *  - C. [InkChromeBudget.fitStyleFor] 退回 [InkChromeBudget.fitStyle]，
 *    `bodyMinHeightDp` 用固定 [InkChromeBudget.BODY_MIN_HEIGHT_DP] 120f；
 *  - D. 宽度表传空（`slotWidthsDp = emptyList()`），回落接线前旧路径；
 *  - E. `fontScale` 传 1f（sp 与 dp 同尺口径）；
 *  - F. `remainLabel` 传空串（`{剩余时长}` 落空槽、不残留占位符）。
 *
 * 口径常量：行内左右 padding 各 16dp；四边距页眉上 / 下、页脚上各 6dp，页脚下
 * 66dp（6dp 配置 + 60dp 底栏预留）；行高系数 [InkChromeMetrics.LINE_HEIGHT_FACTOR]
 * 1.45；两行总高 `rows(s) = 2.9·s + 86`；槽宽下限
 * [InkChromeLayout.MIN_SLOT_WIDTH_DP] 24dp；字号下限 9sp。
 */
class InkChromeFallbackDrillTest {

    private companion object {
        const val PAD_LR = 16f
        const val HEADER_TOP = 6f
        const val HEADER_BOTTOM = 6f
        const val FOOTER_TOP = 6f
        const val FOOTER_BOTTOM = 66f
    }

    private fun values(
        bookName: String = "红楼梦",
        chapterTitle: String = "第一章 风起",
        page: String = "3",
        totalPages: String = "12",
        readProgress: String = "25%",
        chapter: String = "1",
        totalChapters: String = "120",
        time: String = "08:30",
        battery: Int = 100,
        remain: String = "剩 3 分钟",
    ) = ReaderInfoValues(
        bookName = bookName,
        chapterTitle = chapterTitle,
        time = time,
        battery = battery,
        page = page,
        totalPages = totalPages,
        readProgress = readProgress,
        chapter = chapter,
        totalChapters = totalChapters,
        remain = remain,
    )

    /** 只配页眉三槽（模板串；null = 回落编号 0 空模板），页脚三槽全空。 */
    private fun headerBindings(
        left: String? = null,
        middle: String? = null,
        right: String? = null,
    ): List<ChromeBinding> = InkChromeSix.bindingsOf(
        0, left, 0, middle, 0, right,
        0, null, 0, null, 0, null,
    )

    /** 只配页脚三槽，页眉三槽全空。 */
    private fun footerBindings(
        left: String? = null,
        middle: String? = null,
        right: String? = null,
    ): List<ChromeBinding> = InkChromeSix.bindingsOf(
        0, null, 0, null, 0, null,
        0, left, 0, middle, 0, right,
    )

    // ======================================================================
    // A. gateHeaderProgress：true（默认按槽门禁）→ false（退旧行为，进度槽原样上屏）
    // ======================================================================

    @Test
    fun `A1 退之前 默认门禁开启 未就绪阅读进度槽落空 页眉行不可见`() {
        val slots = InkChromeSix.assemble(
            headerBindings(left = "{阅读进度}"),
            values(readProgress = "0%"),
            chapterReady = false,
            gateHeaderProgress = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertFalse(slots.headerVisible)
    }

    @Test
    fun `A2 退之后 gateHeaderProgress false 进度槽原样上屏 页眉行可见`() {
        val slots = InkChromeSix.assemble(
            headerBindings(left = "{阅读进度}"),
            values(readProgress = "0%"),
            chapterReady = false,
            gateHeaderProgress = false,
        )
        assertEquals("0%", slots.headerLeft)
        assertTrue(slots.headerVisible)
    }

    @Test
    fun `A3 退之后非进度时间槽两档逐字一致 六槽文本均为有限串`() {
        val on = InkChromeSix.assemble(
            headerBindings(middle = "{时间}"),
            values(),
            chapterReady = false,
            gateHeaderProgress = true,
        )
        val off = InkChromeSix.assemble(
            headerBindings(middle = "{时间}"),
            values(),
            chapterReady = false,
            gateHeaderProgress = false,
        )
        assertEquals(on.headerMiddle, off.headerMiddle)
        assertEquals("", off.headerLeft)
        assertEquals("08:30", off.headerMiddle)
        assertEquals("", off.headerRight)
        assertTrue(off.headerVisible)
    }

    @Test
    fun `A4 页眉回退档不污染页脚 页脚三槽与可见性两档一致`() {
        val bindings = headerBindings(left = "{阅读进度}", middle = "{时间}")
        val on = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            chapterReady = false, gateHeaderProgress = true,
        )
        val off = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            chapterReady = false, gateHeaderProgress = false,
        )
        assertEquals(on.footerLeft, off.footerLeft)
        assertEquals(on.footerMiddle, off.footerMiddle)
        assertEquals(on.footerRight, off.footerRight)
        assertEquals(on.footerVisible, off.footerVisible)
        assertEquals("", off.footerLeft)
        assertEquals("", off.footerMiddle)
        assertEquals("", off.footerRight)
        assertFalse(off.footerVisible)
    }

    // ======================================================================
    // B. gateFooterProgress：true（默认整行门禁）→ false（按槽门禁，行可见不绑 chapterReady）
    // ======================================================================

    @Test
    fun `B1 退之前 默认整行门禁 未就绪页脚整行不可见 槽文本保留真值`() {
        val bindings = footerBindings(
            left = "{时间}", middle = "{阅读进度}", right = "{书名}",
        )
        val slots = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            chapterReady = false, gateFooterProgress = true,
        )
        assertFalse(slots.footerVisible)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("0%", slots.footerMiddle)
        assertEquals("红楼梦", slots.footerRight)
    }

    @Test
    fun `B2 退之后 gateFooterProgress false 按槽门禁 进度槽落空 非进度槽照显 行可见`() {
        val bindings = footerBindings(
            left = "{时间}", middle = "{阅读进度}", right = "{书名}",
        )
        val slots = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            chapterReady = false, gateFooterProgress = false,
        )
        assertTrue(slots.footerVisible)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("红楼梦", slots.footerRight)
    }

    @Test
    fun `B3 退之后按槽掩码 rowGate false 三槽全放行 无进度槽被收空`() {
        val bindings = footerBindings(
            left = "{阅读进度}", middle = "{页码}", right = "{书名}",
        )
        assertEquals(listOf(true, true, false), InkChromeSix.footerGateMask(bindings, rowGate = true))
        assertEquals(listOf(false, false, false), InkChromeSix.footerGateMask(bindings, rowGate = false))
    }

    @Test
    fun `B4 退之后空绑定列表 页脚三槽落空 行不可见 不崩`() {
        val slots = InkChromeSix.assemble(
            emptyList(), values(),
            chapterReady = false, gateFooterProgress = false,
        )
        assertFalse(slots.footerVisible)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
        listOf(slots.footerLeft, slots.footerMiddle, slots.footerRight).forEach {
            assertTrue(it == "")
        }
    }

    // ======================================================================
    // C. fitStyleFor → fitStyle（bodyMinHeightDp 固定 120f）
    // ======================================================================

    @Test
    fun `C1 退之前 新路径 fitStyleFor 50sp 400dp 自适应保底更早降到 25sp`() {
        val style = ChromeTextStyle(fontSizeSp = 50f)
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
    }

    @Test
    fun `C2 退之后 fitStyle 固定 120dp 同输入不降档 保持 50sp`() {
        val style = ChromeTextStyle(fontSizeSp = 50f)
        val legacy = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 400f,
            bodyMinHeightDp = InkChromeBudget.BODY_MIN_HEIGHT_DP,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(50f, legacy.fontSizeSp, 0f)
    }

    @Test
    fun `C3 退之后超小屏 字号触底 9sp 有限非负 不出 NaN`() {
        val style = ChromeTextStyle(fontSizeSp = 50f)
        val legacy = InkChromeBudget.fitStyle(
            preferred = style,
            viewHeightDp = 100f,
            bodyMinHeightDp = InkChromeBudget.BODY_MIN_HEIGHT_DP,
            headerTopDp = HEADER_TOP,
            headerBottomDp = HEADER_BOTTOM,
            footerTopDp = FOOTER_TOP,
            footerBottomDp = FOOTER_BOTTOM,
        )
        assertEquals(9f, legacy.fontSizeSp, 0f)
        assertTrue(legacy.fontSizeSp >= 9f)
        assertTrue(legacy.fontSizeSp.isFinite())
        assertFalse(legacy.fontSizeSp.isNaN())
    }

    @Test
    fun `C4 常规屏 12sp 800dp 两路逐值相同 回退零观感差`() {
        val style = ChromeTextStyle(
            fontSizeSp = 12f,
            colorArgb = 0x112233,
            maxLines = 1,
            overflowEllipsis = false,
        )
        val legacy = InkChromeBudget.fitStyle(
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
        assertSame(style, legacy)
        assertEquals(legacy.fontSizeSp, relieved.fontSizeSp, 0f)
        assertEquals(legacy.colorArgb, relieved.colorArgb)
        assertEquals(legacy.maxLines, relieved.maxLines)
        assertEquals(legacy.overflowEllipsis, relieved.overflowEllipsis)
    }

    // ======================================================================
    // D. 宽度表：不再有"传空 → 关掉预截断"的能力降级路径
    //    Shell 侧一律 clampedSlotWidths 顶到 24dp 下限；空表 / NaN 表只剩纯函数层的防御语义。
    // ======================================================================

    @Test
    fun `D1 合法六槽表 页眉左槽净宽 256dp`() {
        val row = InkChromeLayout.rowSlotWidthsDp(800f, PAD_LR, PAD_LR)
        val table = row + row
        assertTrue(InkChromeLayout.widthTableUsable(table))
        assertEquals(256f, InkChromeLayout.slotWidthDpAt(table, InkChromeLayout.ORDINAL_HEADER_LEFT), 1e-3f)
    }

    @Test
    fun `D2 窄屏槽宽顶到下限后 截断照常发生 不出现空表旧路径`() {
        val row = InkChromeLayout.rowSlotWidthsDp(96f, PAD_LR, PAD_LR)
        val clamped = InkChromeLayout.clampedSlotWidths(row + row)
        assertTrue(InkChromeLayout.widthTableUsable(clamped))
        val width = InkChromeLayout.slotWidthDpAt(clamped, InkChromeLayout.ORDINAL_HEADER_LEFT)
        assertEquals(InkChromeLayout.MIN_SLOT_WIDTH_DP, width ?: -1f, 0f)
        val truncated = InkChromeLayout.preTruncatedText(
            text = "一段较长的页眉文本",
            slotWidthDp = width,
            fontSizeSp = 12f,
            overflowEllipsis = true,
            fontScale = 1f,
        )
        assertTrue(truncated != null && truncated.length < "一段较长的页眉文本".length)
    }

    @Test
    fun `D3 空表在纯函数层仍安全返回 null 但 Shell 侧不再产生空表`() {
        listOf(
            InkChromeLayout.ORDINAL_HEADER_LEFT,
            InkChromeLayout.ORDINAL_HEADER_MIDDLE,
            InkChromeLayout.ORDINAL_HEADER_RIGHT,
            InkChromeLayout.ORDINAL_FOOTER_LEFT,
            InkChromeLayout.ORDINAL_FOOTER_MIDDLE,
            InkChromeLayout.ORDINAL_FOOTER_RIGHT,
        ).forEach { ordinal ->
            assertEquals(null, InkChromeLayout.slotWidthDpAt(emptyList(), ordinal))
        }
        // 顶下限后的表恒非空，槽宽恒可取值——降级分支在上游就被消灭
        val widths = InkChromeLayout.clampedSlotWidths(InkChromeLayout.rowSlotWidthsDp(0f, PAD_LR, PAD_LR))
        assertTrue(widths.isNotEmpty())
        assertTrue(InkChromeLayout.slotWidthDpAt(widths, InkChromeLayout.ORDINAL_FOOTER_RIGHT) != null)
    }

    @Test
    fun `D4 含 NaN 的表经顶下限归一 不产 NaN 槽宽且仍可截断`() {
        val table = listOf(256f, Float.NaN, 256f, 256f, 256f, 256f)
        assertFalse(InkChromeLayout.widthTableUsable(table))
        val clamped = InkChromeLayout.clampedSlotWidths(table)
        assertTrue(InkChromeLayout.widthTableUsable(clamped))
        val middle = InkChromeLayout.slotWidthDpAt(clamped, InkChromeLayout.ORDINAL_HEADER_MIDDLE)
        assertTrue(middle != null)
        assertEquals(InkChromeLayout.MIN_SLOT_WIDTH_DP, middle ?: -1f, 0f)
        assertFalse((middle ?: Float.NaN).isNaN())
    }

    // ======================================================================
    // E. fontScale 传 1f：sp 与 dp 同尺，em 上限不按系统倍率收缩
    // ======================================================================

    @Test
    fun `E1 退之前 fontScale 1.3 40dp 槽宽 12sp 折算 2.5641em`() {
        assertEquals(2.5641f, InkChromeLayout.slotWidthEm(40f, 12f, 1.3f), 1e-3f)
    }

    @Test
    fun `E2 退之后 fontScale 1f 同槽宽折算 3.3333em`() {
        assertEquals(40f / 12f, InkChromeLayout.slotWidthEm(40f, 12f, 1f), 1e-3f)
    }

    @Test
    fun `E3 退之后 fontScale 非正回落 0em 不产负 em`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, 0f), 1e-3f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 12f, -1.3f), 1e-3f)
        listOf(
            InkChromeLayout.slotWidthEm(40f, 12f, 0f),
            InkChromeLayout.slotWidthEm(40f, 12f, -1.3f),
        ).forEach { em -> assertTrue(em >= 0f && em.isFinite()) }
    }

    @Test
    fun `E4 空槽宽或非正字号 折算 0em 不崩`() {
        assertEquals(0f, InkChromeLayout.slotWidthEm(0f, 12f, 1f), 1e-3f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(-8f, 12f, 1f), 1e-3f)
        assertEquals(0f, InkChromeLayout.slotWidthEm(40f, 0f, 1f), 1e-3f)
    }

    // ======================================================================
    // F. remainLabel 传空串：{剩余时长} 落空槽，不残留占位符
    // ======================================================================

    @Test
    fun `F1 退之前 传入 remainLabel 剩 3 分钟 纯 remain 槽上屏 页脚行可见`() {
        val bindings = footerBindings(right = "{剩余时长}")
        val slots = InkChromeSix.assemble(bindings, values(remain = "剩 3 分钟"))
        assertEquals("剩 3 分钟", slots.footerRight)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `F2 退之后 remainLabel 空串 纯 remain 槽落空 页脚行不可见 不残留占位符`() {
        val bindings = footerBindings(right = "{剩余时长}")
        val slots = InkChromeSix.assemble(bindings, values(remain = ""))
        assertEquals("", slots.footerRight)
        assertFalse(slots.footerVisible)
        assertFalse(slots.footerRight.contains("{剩余时长}"))
    }

    @Test
    fun `F3 混排槽 空 remain 段不占字 章节真值照显 行仍可见`() {
        val bindings = footerBindings(middle = "{章节} {剩余时长}")
        val filled = InkChromeSix.assemble(bindings, values(remain = "剩 12 分钟"))
        assertEquals("第一章 风起 剩 12 分钟", filled.footerMiddle)
        assertTrue(filled.footerVisible)

        val empty = InkChromeSix.assemble(bindings, values(remain = ""))
        assertEquals("第一章 风起", empty.footerMiddle)
        assertTrue(empty.footerVisible)
        assertFalse(empty.footerMiddle.contains("{剩余时长}"))
    }

    @Test
    fun `F4 退之后多槽同挂 remain 空串各自落空 不残留占位符`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, "{剩余时长}",
            0, null, 0, null, 0, "{剩余时长}",
        )
        val slots = InkChromeSix.assemble(bindings, values(remain = ""))
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerRight)
        assertFalse(slots.headerRight.contains("{剩余时长}"))
        assertFalse(slots.footerRight.contains("{剩余时长}"))
        assertFalse(slots.headerVisible)
        assertFalse(slots.footerVisible)
    }
}
