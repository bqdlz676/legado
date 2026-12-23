package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W12 页脚按槽门禁推导单测（离线 JVM，不触 Android / ReadTipConfig / ReadBook / Compose）。
 *
 * 覆盖：
 *  - [InkChromeSix.footerSlotNeedsChapterReady] 按槽位绑定内容自动推导：进度类占位符 / 旧类型编号
 *    回落模板命中进度 → `true`；书名 / 章节标题 / 时间 / 电量 / 剩余时长 → `false`；
 *  - [InkChromeSix.footerGateMask] 三槽掩码：`rowGate=true` 逐槽推导，`rowGate=false` 全放行；
 *  - [InkChromeSix.assemble] 按槽分支（`gateFooterProgress=false`）未就绪进度槽落空、非进度槽照显；
 *  - 页眉门禁回归、页脚隐藏模式、空绑定 / 空模板兜底。
 *
 * 进度类归属沿用本件既有 [InkChromeSix.slotNeedsChapterReady] 清单（`{阅读进度}` / `{页码}` /
 * `{总页数}` / `{章节序号}` / `{章节总数}`）；`{剩余时长}` 未纳入进度类。
 */
class InkChromeSixFooterGateTest {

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

    /** 构造一个页脚槽位绑定（旧类型编号 0 + 自定义模板；`null` 模板回落编号模板）。 */
    private fun footer(slot: ChromeSlot, legacyType: Int, template: String? = null) =
        ChromeBinding(ChromeRegion.Footer, slot, legacyType, template)

    // ---- 槽位推导：footerSlotNeedsChapterReady ----

    @Test
    fun `阅读进度槽需门禁 未就绪落空`() {
        val binding = footer(ChromeSlot.Middle, 0, "{阅读进度}")
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(binding))
        val slots = InkChromeSix.assemble(
            listOf(binding), values(readProgress = "0%"),
            chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("", slots.footerMiddle)
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `页码总页数槽需门禁`() {
        val binding = footer(ChromeSlot.Middle, 0, "{页码}/{总页数}")
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(binding))
    }

    @Test
    fun `章节序号章节总数槽需门禁`() {
        val binding = footer(ChromeSlot.Middle, 0, "{章节序号}/{章节总数}")
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(binding))
    }

    @Test
    fun `时间槽不需门禁 未就绪照常出字`() {
        val binding = footer(ChromeSlot.Left, 0, "{时间}")
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(binding))
        val slots = InkChromeSix.assemble(
            listOf(binding), values(), chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("08:30", slots.footerLeft)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `电量槽不需门禁`() {
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 0, "{电量}")))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 0, "{电量图标}")))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 0, "{电量图标数值}")))
    }

    @Test
    fun `书名槽与章节标题槽不需门禁`() {
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 0, "{书名}")))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Right, 0, "{章节}")))
    }

    @Test
    fun `剩余时长槽不纳入进度类 不需门禁`() {
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Right, 0, "{剩余时长}")))
    }

    @Test
    fun `旧类型编号回落模板 进度编号需门禁`() {
        // 4=page `{页码}/{总页数}`；5=totalProgress `{阅读进度}`；6=pageAndTotal；11=totalProgress1。
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 4)))
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 5)))
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Right, 6)))
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 11)))
    }

    @Test
    fun `旧类型编号回落模板 非进度编号不需门禁`() {
        // 1=chapterTitle `{章节}`；2=time `{时间}`；3=battery `{电量图标}`；7=bookName `{书名}`；
        // 8=timeBattery；9=timeBatteryPercentage；0=none 回落空串。
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 1)))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 2)))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Right, 3)))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 7)))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 8)))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Right, 9)))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 0)))
    }

    @Test
    fun `混合槽书名加页码 整槽需门禁 保守口径`() {
        val binding = footer(ChromeSlot.Left, 0, "{书名} {页码}")
        assertTrue(InkChromeSix.footerSlotNeedsChapterReady(binding))
        val slots = InkChromeSix.assemble(
            listOf(binding), values(page = "0"), chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("", slots.footerLeft)
        assertFalse(slots.footerVisible)
    }

    // ---- 三槽掩码：footerGateMask ----

    @Test
    fun `掩码三槽顺序左中右 进度槽置真`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, "{时间}", 0, "{阅读进度}", 0, "{书名}",
        )
        assertEquals(listOf(false, true, false), InkChromeSix.footerGateMask(bindings, rowGate = true))
    }

    @Test
    fun `进度槽在右侧 掩码右槽置真`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, "{书名}", 0, "{电量}", 0, "{页码}/{总页数}",
        )
        assertEquals(listOf(false, false, true), InkChromeSix.footerGateMask(bindings, rowGate = true))
    }

    @Test
    fun `rowGate false 三槽全放行 掩码全假`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, "{阅读进度}", 0, "{页码}", 0, "{书名}",
        )
        assertEquals(listOf(false, false, false), InkChromeSix.footerGateMask(bindings, rowGate = false))
    }

    @Test
    fun `页眉绑定不参与页脚掩码`() {
        val bindings = InkChromeSix.bindingsOf(
            0, "{阅读进度}", 0, null, 0, null,
            0, null, 0, null, 0, null,
        )
        assertEquals(listOf(false, false, false), InkChromeSix.footerGateMask(bindings, rowGate = true))
    }

    @Test
    fun `空绑定列表掩码三槽全假兜底`() {
        assertEquals(listOf(false, false, false), InkChromeSix.footerGateMask(emptyList(), rowGate = true))
    }

    @Test
    fun `空模板与纯空白模板不需门禁`() {
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Left, 0, "")))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Middle, 0, "   ")))
        assertFalse(InkChromeSix.footerSlotNeedsChapterReady(footer(ChromeSlot.Right, 0, null)))
    }

    // ---- assemble 装配口径回归 ----

    @Test
    fun `章就绪时页脚全槽正常上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, "{书名}", 0, "{阅读进度}", 0, "{页码}/{总页数}",
        )
        val slots = InkChromeSix.assemble(bindings, values(), chapterReady = true)
        assertTrue(slots.footerVisible)
        assertEquals("红楼梦", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/12", slots.footerRight)
    }

    @Test
    fun `按槽分支未就绪 进度槽落空时间槽照显`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, "{时间}", 0, "{阅读进度}", 0, "{书名}",
        )
        val slots = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false, gateFooterProgress = false,
        )
        assertTrue(slots.footerVisible)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("红楼梦", slots.footerRight)
    }

    @Test
    fun `页脚隐藏模式 行不可见 槽文本口径不受门禁影响`() {
        val bindings = InkChromeSix.bindingsOf(
            0, null, 0, null, 0, null,
            0, "{时间}", 0, "{阅读进度}", 0, null,
        )
        val hidden = InkChromeSix.assemble(
            bindings, values(), footerMode = FooterMode.HIDE, chapterReady = false,
        )
        assertFalse(hidden.footerVisible)
        // 默认整行门禁口径：隐藏模式下行不可见；槽文本保留真值渲染（与既有整行门禁口径一致）。
        assertEquals("08:30", hidden.footerLeft)
        assertEquals("25%", hidden.footerMiddle)
    }

    @Test
    fun `页眉门禁回归 页脚推导不污染页眉`() {
        val bindings = InkChromeSix.bindingsOf(
            0, "{阅读进度}", 0, "{时间}", 0, null,
            0, "{时间}", 0, "{阅读进度}", 0, null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
        )
        // 页眉：既有 gateHeaderProgress 按槽门禁，进度槽落空、时间槽照显。
        assertEquals("", notReady.headerLeft)
        assertEquals("08:30", notReady.headerMiddle)
        // 页脚：默认整行门禁口径，未就绪整行不可见（槽文本保留真值）。
        assertFalse(notReady.footerVisible)
        assertEquals("08:30", notReady.footerLeft)
        assertEquals("0%", notReady.footerMiddle)
    }
}
