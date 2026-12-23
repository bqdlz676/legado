package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W93 空态六槽回归矩阵（阶段三 W93，判据 X23）。
 *
 * 覆盖空态维度：`chapterReady` 真 / 假 × `gateHeaderProgress` 真 / 假 ×
 * `gateFooterProgress` 真 / 假 × 页眉模式 {0 随状态栏(状态栏可见 / 不可见), 1 始终, 2 隐藏}
 * × 页脚模式 {0 显示, 1 隐藏} × 数据空态 {全部空, 只有书名, 单页 1/1, 剩余≤0, 电量 -1}。
 *
 * 口径实读自主体（行号见桶内《规则表.md》）：
 *  - 页眉可见 = 三槽有字 ∧ 模式允许（`InkChromeSix.kt:330-331`）；
 *  - 页脚整行门禁（默认）= 章就绪 ∧ 三槽有字 ∧ 模式允许（`InkChromeSix.kt:332-334`）；
 *  - 页脚按槽门禁（`gateFooterProgress=false`）= 三槽有字 ∧ 模式允许，进度类槽各自落空
 *    （`InkChromeSix.kt:302-306, 336-337`）；
 *  - 未就绪时进度类槽（`{阅读进度}`/`{页码}`/`{总页数}`/`{章节序号}`/`{章节总数}`）落空，
 *    书名 / 章节 / 时间 / 电量 / 剩余时长槽不受门禁（`InkChromeSix.kt:186-199`）；
 *  - 电量 -1：`{电量}` 落空串，图标段不追加，不假 100%（`ReaderInfoTemplate.kt:103-105`，
 *    `InkChromeSix.kt:165-172`）；剩余时长 ≤0 落空串（`InkChromeCore.kt:35-37`）。
 *
 * 离线 JVM，不触 Android / ReadTipConfig / ReadBook / Compose。
 */
class InkChromeSixEmptyStateMatrixTest {

    private fun values(
        bookName: String = "红楼梦",
        chapterTitle: String = "第一章 风起",
        time: String = "08:30",
        battery: Int = 80,
        page: String = "3",
        totalPages: String = "12",
        readProgress: String = "25%",
        chapter: String = "1",
        totalChapters: String = "120",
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

    /** 全空真值：书名 / 章节 / 时间 / 进度 / 页码 / 章序 / 剩余全空，电量 -1。 */
    private fun emptyValues() = ReaderInfoValues(
        bookName = "", chapterTitle = "", time = "", battery = -1,
        page = "", totalPages = "", readProgress = "", chapter = "",
        totalChapters = "", remain = "",
    )

    /** 只有书名：其余真值全空，电量 -1。 */
    private fun bookOnlyValues() = ReaderInfoValues(
        bookName = "红楼梦", chapterTitle = "", time = "", battery = -1,
        page = "", totalPages = "", readProgress = "", chapter = "",
        totalChapters = "", remain = "",
    )

    /** 单页书：当前页 1 / 总页 1，进度 100%。 */
    private fun singlePageValues() = ReaderInfoValues(
        bookName = "红楼梦", chapterTitle = "第一章", time = "08:30", battery = 80,
        page = "1", totalPages = "1", readProgress = "100%", chapter = "1",
        totalChapters = "1", remain = "剩 1 分钟",
    )

    /** 未就绪原始真值：页码 / 进度 / 章序为 0，供「整行门禁保留原文、行隐藏」口径对照。 */
    private fun notReadyRawValues() = ReaderInfoValues(
        bookName = "红楼梦", chapterTitle = "第一章 风起", time = "08:30", battery = 80,
        page = "0", totalPages = "0", readProgress = "0%", chapter = "0",
        totalChapters = "0", remain = "剩 3 分钟",
    )

    /** P_A：页眉 书名 / 章节 / 时间；页脚 页码 / 阅读进度 / 剩余时长。 */
    private fun profileA() = InkChromeSix.bindingsOf(
        headerLeft = 0, headerLeftTemplate = "{书名}",
        headerMiddle = 0, headerMiddleTemplate = "{章节}",
        headerRight = 0, headerRightTemplate = "{时间}",
        footerLeft = 0, footerLeftTemplate = "{页码}/{总页数}",
        footerMiddle = 0, footerMiddleTemplate = "{阅读进度}",
        footerRight = 0, footerRightTemplate = "{剩余时长}",
    )

    /** P_B：页眉 电量 / 阅读进度 / 电量图标数值；页脚 时间 / 章节序号·总数 / 电量。 */
    private fun profileB() = InkChromeSix.bindingsOf(
        headerLeft = 0, headerLeftTemplate = "{电量}",
        headerMiddle = 0, headerMiddleTemplate = "{阅读进度}",
        headerRight = 0, headerRightTemplate = "{电量图标数值}",
        footerLeft = 0, footerLeftTemplate = "{时间}",
        footerMiddle = 0, footerMiddleTemplate = "{章节序号}/{章节总数}",
        footerRight = 0, footerRightTemplate = "{电量}",
    )

    /** 空绑定：六槽类型编号 0、模板 null，全部落空串。 */
    private fun emptyBindings() = InkChromeSix.bindingsOf(
        0, null, 0, null, 0, null,
        0, null, 0, null, 0, null,
    )

    @Test
    fun `未就绪双门禁开 页眉非进度槽照显 页脚整行隐藏`() {
        val slots = InkChromeSix.assemble(
            bindings = profileA(),
            values = notReadyRawValues(),
            chapterReady = false,
        )
        // 书名 / 章节 / 时间不属于进度类，未就绪不受门禁。
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30", slots.headerRight)
        assertTrue(slots.headerVisible)
        // 整行门禁：未就绪整行收空态，不出孤立 0% / 0/0。
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `未就绪页脚按槽门禁 进度页码槽落空 剩余时长槽照显`() {
        val slots = InkChromeSix.assemble(
            bindings = profileA(),
            values = notReadyRawValues(),
            chapterReady = false,
            gateFooterProgress = false,
        )
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("剩 3 分钟", slots.footerRight)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `页眉门禁回退 false 未就绪进度页码原样上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = "{页码}/{总页数}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings = bindings,
            values = notReadyRawValues(),
            chapterReady = false,
            gateHeaderProgress = false,
        )
        assertEquals("0%", slots.headerLeft)
        assertEquals("0/0", slots.headerMiddle)
        assertTrue(slots.headerVisible)
    }

    @Test
    fun `就绪满配 六槽文本齐全 两行可见`() {
        val slots = InkChromeSix.assemble(profileA(), values(), chapterReady = true)
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("剩 3 分钟", slots.footerRight)
        assertTrue(slots.headerVisible)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `全部空真值 就绪与未就绪两行都不显示`() {
        val ready = InkChromeSix.assemble(profileA(), emptyValues(), chapterReady = true)
        assertFalse(ready.headerVisible)
        assertFalse(ready.footerVisible)
        assertEquals("", ready.footerLeft)
        assertEquals("", ready.footerMiddle)

        val notReady = InkChromeSix.assemble(
            profileA(), emptyValues(), chapterReady = false, gateFooterProgress = false,
        )
        assertFalse(notReady.headerVisible)
        assertFalse(notReady.footerVisible)
    }

    @Test
    fun `只有书名 页眉书名上屏 页脚槽全空行隐藏`() {
        val slots = InkChromeSix.assemble(
            profileA(), bookOnlyValues(), chapterReady = false,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
        assertTrue(slots.headerVisible)
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `单页书就绪 页码槽出 1／1 无 0／0 怪值`() {
        val slots = InkChromeSix.assemble(
            profileA(), singlePageValues(), chapterReady = true,
        )
        assertEquals("1/1", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertTrue(slots.footerVisible)
        assertFalse(slots.footerLeft.contains("0/"))
    }

    @Test
    fun `剩余时长≤0 纯剩余槽落空 其余页脚槽在则行可见`() {
        val slots = InkChromeSix.assemble(
            profileA(), values(remain = ""), chapterReady = true,
        )
        assertEquals("", slots.footerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `电量-1 电量文本槽与图标数值槽双双落空`() {
        val slots = InkChromeSix.assemble(
            profileB(), values(battery = -1), chapterReady = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerRight)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("1/120", slots.footerMiddle)
    }

    @Test
    fun `页眉模式0 状态栏可见 有字也整行隐藏`() {
        val slots = InkChromeSix.assemble(
            profileA(), values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = true,
            chapterReady = true,
        )
        assertFalse(slots.headerVisible)
        assertTrue(slots.footerVisible)
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("25%", slots.footerMiddle)
    }

    @Test
    fun `页眉模式0 状态栏隐藏 有字整行显示`() {
        val slots = InkChromeSix.assemble(
            profileA(), values(),
            headerMode = HeaderMode.FOLLOW_STATUS_BAR, statusBarVisible = false,
            chapterReady = true,
        )
        assertTrue(slots.headerVisible)
        assertTrue(slots.footerVisible)
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("3/12", slots.footerLeft)
    }

    @Test
    fun `页眉模式2 始终隐藏 槽文本保留但行不可见`() {
        val slots = InkChromeSix.assemble(
            profileA(), values(), headerMode = HeaderMode.HIDE, chapterReady = true,
        )
        assertFalse(slots.headerVisible)
        assertEquals("红楼梦", slots.headerLeft)
        assertTrue(slots.footerVisible)
    }

    @Test
    fun `页脚模式1 隐藏 行不可见 槽文本保留`() {
        val slots = InkChromeSix.assemble(
            profileA(), values(), footerMode = FooterMode.HIDE, chapterReady = true,
        )
        assertFalse(slots.footerVisible)
        assertEquals("25%", slots.footerMiddle)
        assertTrue(slots.headerVisible)
    }

    @Test
    fun `空绑定六槽无模板 两行不显示`() {
        val slots = InkChromeSix.assemble(emptyBindings(), values(), chapterReady = true)
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
        assertFalse(slots.headerVisible)
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `按槽门禁未就绪 章节序号槽落空 时间电量槽照显`() {
        val slots = InkChromeSix.assemble(
            bindings = profileB(),
            values = notReadyRawValues(),
            chapterReady = false,
            gateFooterProgress = false,
        )
        assertEquals("", slots.footerMiddle)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("80%", slots.footerRight)
        assertTrue(slots.footerVisible)
        // 页眉进度槽同样按槽门禁落空。
        assertEquals("", slots.headerMiddle)
    }

    @Test
    fun `书名页码混合槽 未就绪整槽落空 不残留书名`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{书名} {页码}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings = bindings, values = notReadyRawValues(), chapterReady = false,
        )
        assertEquals("", slots.headerLeft)
        assertFalse(slots.headerVisible)
    }

    @Test
    fun `电量-1 纯图标槽落空 电量正常时编码图标标记`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{电量图标}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val dead = InkChromeSix.assemble(bindings, values(battery = -1), chapterReady = true)
        assertEquals("", dead.headerLeft)

        val alive = InkChromeSix.assemble(bindings, values(battery = 80), chapterReady = true)
        assertTrue(alive.headerLeft.startsWith(BATTERY_ICON_MARKER))
        assertTrue(alive.headerLeft.endsWith("80"))
    }

    @Test
    fun `未就绪按槽门禁 纯书名页脚槽保留 行可见`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{书名}",
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings = bindings,
            values = bookOnlyValues(),
            chapterReady = false,
            gateFooterProgress = false,
        )
        assertEquals("红楼梦", slots.footerLeft)
        assertTrue(slots.footerVisible)
    }
}
