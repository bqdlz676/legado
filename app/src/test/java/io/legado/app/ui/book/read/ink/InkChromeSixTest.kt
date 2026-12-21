package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六槽 + 占位符真替换单测（离线 JVM，不触 Android / ReadTipConfig / ReadBook）。
 *
 * 覆盖：槽位顺序、模板选取、{章节}{页码} 等占位符真值替换、纯图标槽标记编码 / 数值槽降级、
 * 空白模板空槽、页眉页脚模式可见性、旧四段口径回落；
 * N6 追加：页眉进度槽 chapterReady 按槽门禁（进度类槽落空，时间 / 电量 / 书名槽不受影响），
 * 以及门禁回退开关；
 * W5-B 追加：页脚门禁两口径钉住——默认 `gateFooterProgress=true` 整行门禁（等价现状，
 * 未就绪整行隐藏），`false` 改为按槽门禁（行可见、进度类槽落空、时间 / 电量槽照显），
 * 页眉 / 页脚两个门禁开关互不干扰。
 */
class InkChromeSixTest {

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
    )

    @Test
    fun `六槽顺序固定为页眉三槽在前页脚三槽在后`() {
        assertEquals(
            listOf(
                ChromeRegion.Header to ChromeSlot.Left,
                ChromeRegion.Header to ChromeSlot.Middle,
                ChromeRegion.Header to ChromeSlot.Right,
                ChromeRegion.Footer to ChromeSlot.Left,
                ChromeRegion.Footer to ChromeSlot.Middle,
                ChromeRegion.Footer to ChromeSlot.Right,
            ),
            InkChromeSix.slots,
        )
    }

    @Test
    fun `占位符真替换 章节与页码`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{章节}",
            footerMiddle = 0, footerMiddleTemplate = "{页码}/{总页数}",
            footerRight = 0, footerRightTemplate = "{章节序号}·{阅读进度}",
        )
        val slots = InkChromeSix.assemble(bindings, values())
        assertEquals("第一章 风起", slots.footerLeft)
        assertEquals("3/12", slots.footerMiddle)
        assertEquals("1·25%", slots.footerRight)
        assertTrue(slots.footerVisible)
        assertFalse(slots.headerVisible)
    }

    @Test
    fun `自定义模板优先于槽位类型编号`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 2, headerLeftTemplate = "{书名} · {章节}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 7, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(bindings, values())
        assertEquals("红楼梦 · 第一章 风起", slots.headerLeft)
        // 右槽无自定义模板，回落 legacyType=7（{书名}）的保留件模板。
        assertEquals("红楼梦", slots.headerRight)
    }

    @Test
    fun `六槽类型编号全部走保留件模板 时间与电量真替换`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 2, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 10, headerRightTemplate = null,
            footerLeft = 1, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 6, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(bindings, values())
        assertEquals("08:30", slots.headerLeft)
        assertEquals("100%", slots.headerRight)
        assertEquals("第一章 风起", slots.footerLeft)
        assertEquals("3/12 25%", slots.footerRight)
    }

    @Test
    fun `纯电量图标槽编码为标记一 数值图标槽编码为标记二`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 3, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = "{电量图标数值}",
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(bindings, values(battery = 72))
        assertEquals("${BATTERY_ICON_MARKER}72", slots.headerLeft)
        assertEquals("${BATTERY_NUMBER_MARKER}72", slots.headerRight)
    }

    @Test
    fun `空白模板落空槽 整行不可见`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = "   ",
            headerRight = 0, headerRightTemplate = "",
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(bindings, values())
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertFalse(slots.headerVisible)
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `页眉隐藏模式整行不出字 页脚照常`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 7, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 1, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val hidden = InkChromeSix.assemble(
            bindings, values(), headerMode = HeaderMode.HIDE, footerMode = FooterMode.SHOW,
        )
        assertFalse(hidden.headerVisible)
        assertTrue(hidden.footerVisible)
        assertEquals("红楼梦", hidden.headerLeft)

        val followBar = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = true,
        )
        assertFalse(followBar.headerVisible)

        val barHidden = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = false,
        )
        assertTrue(barHidden.headerVisible)
    }

    @Test
    fun `未知占位符判模板非法 回落旧类型原文 不抛未知串上屏`() {
        // X118 §2.2：含未在册占位符 → 模板非法，回落旧类型编号原始模板；旧类型 0（none）映射落空串。
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{未知}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        assertEquals("", InkChromeSix.assemble(bindings, values()).headerLeft)
    }

    @Test
    fun `旧四段口径回落映射保持 patch210 视觉`() {
        // 合并自 InkChromeValuesDirectTest.kt 旧 `旧四段回落映射` 六槽等值用例（S7 跨文件去重，本件为保留方）；
        // 本件另含 chapterReady=false 整行不可见分支，覆盖更全。
        val slots = ChromeSlotTexts.fromSegments(
            InkChromeSegments(
                bookName = "红楼梦",
                chapterName = "第一章 风起",
                pageLabel = "1 / 9",
                progressLabel = "11%",
                remainLabel = "剩 3 分钟",
                chapterReady = true,
            ),
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("1 / 9", slots.footerLeft)
        assertEquals("11%", slots.footerMiddle)
        assertEquals("剩 3 分钟", slots.footerRight)
        assertTrue(slots.headerVisible)
        assertTrue(slots.footerVisible)
        assertEquals("1 / 9", slots.text(ChromeRegion.Footer, ChromeSlot.Left))

        // 章 / 页未就绪（chapterReady = false）时页脚整行不可见，口径随 `InkChromeSegments.footerVisible`。
        val notReady = ChromeSlotTexts.fromSegments(
            InkChromeSegments(pageLabel = "1 / 9", progressLabel = "11%", chapterReady = false),
        )
        assertFalse(notReady.footerVisible)
    }

    @Test
    fun `章未就绪时页脚整行收空态 不出孤立进度`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = "{阅读进度}",
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(bindings, values(readProgress = "0%"))
        assertTrue(ready.footerVisible)
        assertEquals("0%", ready.footerMiddle)
        val notReady = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
        )
        assertFalse(notReady.footerVisible)
    }

    // ---- N6：页眉进度槽按槽门禁 ----

    @Test
    fun `页眉阅读进度槽章未就绪落空 不出孤立0pct`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
        )
        assertEquals("", notReady.headerLeft)
        assertFalse(notReady.headerVisible)
    }

    @Test
    fun `页眉时间槽章未就绪不受门禁影响`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{时间}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(bindings, values(), chapterReady = false)
        assertEquals("08:30", notReady.headerLeft)
        assertTrue(notReady.headerVisible)
    }

    @Test
    fun `页眉电量槽章未就绪不受门禁影响`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{电量}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = "{电量图标数值}",
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(bindings, values(battery = 72), chapterReady = false)
        assertEquals("72%", notReady.headerLeft)
        assertEquals("${BATTERY_NUMBER_MARKER}72", notReady.headerRight)
    }

    @Test
    fun `页眉书名页码混合槽整槽落空 保守口径`() {
        // 槽内只要含任一进度占位符，整槽落空，不做半槽保留：未就绪时页码真值本身为空，
        // 半槽保留易留下残字或孤立分隔符。
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{书名} {页码}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(bindings, values(page = "0"), chapterReady = false)
        assertEquals("", notReady.headerLeft)

        // 对照：纯书名槽（不含进度占位符）未就绪仍上屏。
        val bookOnly = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{书名}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(bookOnly, values(), chapterReady = false)
        assertEquals("红楼梦", ready.headerLeft)
    }

    @Test
    fun `章就绪时页眉进度与页码槽原样上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = "{页码}/{总页数}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(bindings, values(), chapterReady = true)
        assertEquals("25%", ready.headerLeft)
        assertEquals("3/12", ready.headerMiddle)
        assertTrue(ready.headerVisible)
    }

    @Test
    fun `页码为0边界 未就绪进度页码槽落空`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = "{页码}/{总页数}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(page = "0", totalPages = "0", readProgress = "0%"),
            chapterReady = false,
        )
        assertEquals("", notReady.headerMiddle)
    }

    @Test
    fun `页码为1边界 就绪后页码槽正常上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = "{页码}/{总页数}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(
            bindings, values(page = "1", totalPages = "9"), chapterReady = true,
        )
        assertEquals("1/9", ready.headerMiddle)
    }

    @Test
    fun `章节序号章节总数槽章未就绪落空`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{章节序号}/{章节总数}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(bindings, values(), chapterReady = false)
        assertEquals("", notReady.headerLeft)
    }

    @Test
    fun `null模板门禁不崩 回落保留件模板`() {
        // 自定义模板 null：回落类型编号模板；门禁对 null 模板判非进度类，不崩、不误伤。
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 7, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(bindings, values(), chapterReady = false)
        assertEquals("", notReady.headerLeft)
        assertEquals("红楼梦", notReady.headerMiddle)
    }

    @Test
    fun `gateHeaderProgress=false 回退旧行为 页眉进度槽不门禁`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = "{页码}/{总页数}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val legacy = InkChromeSix.assemble(
            bindings, values(readProgress = "0%", page = "0", totalPages = "0"),
            chapterReady = false, gateHeaderProgress = false,
        )
        // 回退口径：页眉槽不做 chapterReady 门禁，进度 / 页码文本原样上屏（旧行为）。
        assertEquals("0%", legacy.headerLeft)
        assertEquals("0/0", legacy.headerMiddle)
        assertTrue(legacy.headerVisible)
    }

    // ---- W5-B：页脚门禁两口径（整行门禁默认 / 按槽门禁可开关） ----

    @Test
    fun `默认 gateFooterProgress=true 未就绪页脚整行隐藏 槽文本保留原文`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{阅读进度}",
            footerMiddle = 0, footerMiddleTemplate = "{页码}/{总页数}",
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(readProgress = "0%", page = "0", totalPages = "0"),
            chapterReady = false,
        )
        // 整行门禁（默认，等价现状）：未就绪整行不可见；true 分支不做按槽收空，槽文本保留原文。
        assertFalse(notReady.footerVisible)
        assertEquals("0%", notReady.footerLeft)
        assertEquals("0/0", notReady.footerMiddle)
    }

    @Test
    fun `默认 gateFooterProgress=true 就绪页脚行可见 进度页码原样上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{阅读进度}",
            footerMiddle = 0, footerMiddleTemplate = "{页码}/{总页数}",
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(bindings, values(), chapterReady = true)
        assertTrue(ready.footerVisible)
        assertEquals("25%", ready.footerLeft)
        assertEquals("3/12", ready.footerMiddle)
    }

    @Test
    fun `gateFooterProgress=false 未就绪行可见 进度类槽落空`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{阅读进度}",
            footerMiddle = 0, footerMiddleTemplate = "{页码}/{总页数}",
            footerRight = 0, footerRightTemplate = "{时间}",
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(readProgress = "0%", page = "0", totalPages = "0"),
            chapterReady = false, gateFooterProgress = false,
        )
        // 按槽门禁：行可见不受 chapterReady 约束；进度类槽落空，非进度时间槽照显。
        assertTrue(notReady.footerVisible)
        assertEquals("", notReady.footerLeft)
        assertEquals("", notReady.footerMiddle)
        assertEquals("08:30", notReady.footerRight)
    }

    @Test
    fun `gateFooterProgress=false 未就绪时间槽与电量槽照显`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{时间}",
            footerMiddle = 0, footerMiddleTemplate = "{电量}",
            footerRight = 0, footerRightTemplate = "{电量图标数值}",
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(battery = 72), chapterReady = false, gateFooterProgress = false,
        )
        assertTrue(notReady.footerVisible)
        assertEquals("08:30", notReady.footerLeft)
        assertEquals("72%", notReady.footerMiddle)
        assertEquals("${BATTERY_NUMBER_MARKER}72", notReady.footerRight)
    }

    @Test
    fun `false 书名页码混合槽整槽落空 纯书名槽保留`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{书名} {页码}",
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(page = "0"), chapterReady = false, gateFooterProgress = false,
        )
        // 保守口径：含任一进度占位符即整槽落空，不做半槽保留。
        assertEquals("", notReady.footerLeft)
        assertFalse(notReady.footerVisible)

        // 对照：纯书名槽（非进度类）未就绪仍上屏。
        val bookOnly = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{书名}",
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(
            bookOnly, values(), chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("红楼梦", ready.footerLeft)
        assertTrue(ready.footerVisible)
    }

    @Test
    fun `false 页码为0边界 进度页码槽落空`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = "{页码}/{总页数}",
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(page = "0", totalPages = "0", readProgress = "0%"),
            chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("", notReady.footerMiddle)
    }

    @Test
    fun `false 页码为1边界 就绪后页码槽正常上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = "{页码}/{总页数}",
            footerRight = 0, footerRightTemplate = null,
        )
        val ready = InkChromeSix.assemble(
            bindings, values(page = "1", totalPages = "9"),
            chapterReady = true, gateFooterProgress = false,
        )
        assertEquals("1/9", ready.footerMiddle)
    }

    @Test
    fun `页眉页脚门禁开关互不干扰`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{时间}",
            footerMiddle = 0, footerMiddleTemplate = "{阅读进度}",
            footerRight = 0, footerRightTemplate = null,
        )
        // 两开关都 true（默认）：页眉进度槽按槽落空；页脚整行门禁，未就绪整行不可见，槽文本保留原文。
        val bothOn = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
        )
        assertEquals("", bothOn.headerLeft)
        assertFalse(bothOn.footerVisible)
        assertEquals("0%", bothOn.footerMiddle)

        // 两开关都 false：页眉回退旧行为不门禁；页脚按槽门禁——行可见、进度槽落空、时间槽照显。
        val bothOff = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
            gateHeaderProgress = false, gateFooterProgress = false,
        )
        assertEquals("0%", bothOff.headerLeft)
        assertTrue(bothOff.footerVisible)
        assertEquals("08:30", bothOff.footerLeft)
        assertEquals("", bothOff.footerMiddle)

        // 交叉组合：页眉门禁开、页脚门禁关，两侧各按各的口径裁决。
        val headerOnFooterOff = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"), chapterReady = false,
            gateFooterProgress = false,
        )
        assertEquals("", headerOnFooterOff.headerLeft)
        assertTrue(headerOnFooterOff.footerVisible)
        assertEquals("08:30", headerOnFooterOff.footerLeft)
        assertEquals("", headerOnFooterOff.footerMiddle)
    }

    @Test
    fun `六槽全空 页眉页脚两行都不显示`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = "   ",
            headerRight = 0, headerRightTemplate = "",
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(), chapterReady = false, gateFooterProgress = false,
        )
        assertFalse(notReady.headerVisible)
        assertFalse(notReady.footerVisible)

        val ready = InkChromeSix.assemble(bindings, values(), chapterReady = true)
        assertFalse(ready.headerVisible)
        assertFalse(ready.footerVisible)
    }

    @Test
    fun `false 章节序号章节总数槽未就绪落空`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{章节序号}/{章节总数}",
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val notReady = InkChromeSix.assemble(
            bindings, values(), chapterReady = false, gateFooterProgress = false,
        )
        assertEquals("", notReady.footerLeft)
    }
}
