package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * W98 六槽上屏黄金快照表（阶段三 W98，判据 X27）。
 *
 * 背景：既有 885 条单测多为「函数返回 X」的单点断言，上屏整串（分隔符 / 空格 /
 * 单位 / 空串行为）没有整体快照；任何人改拼接顺序、多加空格，测试全绿而用户可见。
 * 本件逐行钉死六槽最终字符串：每条用例对六个槽各做一次 `assertEquals` 逐槽等值
 * 断言，不使用 `assertTrue(contains)` 类弱断言。
 *
 * 固定六槽模板：
 *  - 页眉左 `{书名}`；页眉中 `{章节}`；页眉右 `{时间} {电量}`；
 *  - 页脚左 `{页码}/{总页数}`；页脚中 `{阅读进度}`；
 *    页脚右 `{章节序号}/{章节总数} {剩余时长}`。
 *
 * 口径实读自主体（行号见 `黄金快照.csv` 来源列）：
 *  - `{电量}`：`percent < 0` 落空串；否则夹取 0..100 后拼 `%`（ReaderInfoTemplate.kt:103-105）；
 *  - 空段不参与拼接：分隔符只在相邻两段都非空时插入（joinNonBlank）；
 *  - 页码段单边空只出非空段；章节段总数未知或为 1 整段省略；段间统一单空格；
 *  - 槽文本由 `renderTemplate` 拼接后去首尾空白（InkChromeSix.kt:153-177）；
 *  - 章就绪置真，进度类槽不触门禁；本件只钉文本，不裁可见性。
 *
 * 离线 JVM，不触 Android / ReadTipConfig / ReadBook / Compose。
 */
class InkChromeGoldenSnapshotTest {

    private fun goldenBindings() = InkChromeSix.bindingsOf(
        0, "{书名}",
        0, "{章节}",
        0, "{时间} {电量}",
        0, "{页码}/{总页数}",
        0, "{阅读进度}",
        0, "{章节序号}/{章节总数} {剩余时长}",
    )

    @Test
    fun `黄金快照01 标准满值`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照02 全部空`() {
        val values = ReaderInfoValues(
            bookName = "",
            chapterTitle = "",
            time = "",
            battery = -1,
            page = "",
            totalPages = "",
            readProgress = "",
            chapter = "",
            totalChapters = "",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照03 只有书名`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "",
            time = "",
            battery = -1,
            page = "",
            totalPages = "",
            readProgress = "",
            chapter = "",
            totalChapters = "",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照04 单页书1／1`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章",
            time = "08:30",
            battery = 100,
            page = "1",
            totalPages = "1",
            readProgress = "100%",
            chapter = "1",
            totalChapters = "1",
            remain = "剩 1 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章", slots.headerMiddle)
        assertEquals("08:30 100%", slots.headerRight)
        assertEquals("1/1", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertEquals("剩 1 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照05 9999页`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第二章 雪晴",
            time = "08:30",
            battery = 78,
            page = "9999",
            totalPages = "9999",
            readProgress = "99%",
            chapter = "12",
            totalChapters = "340",
            remain = "剩 40 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第二章 雪晴", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("9999/9999", slots.footerLeft)
        assertEquals("99%", slots.footerMiddle)
        assertEquals("12/340 剩 40 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照06 100pct进度`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "终章 尾声",
            time = "23:59",
            battery = 100,
            page = "12",
            totalPages = "12",
            readProgress = "100%",
            chapter = "120",
            totalChapters = "120",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("终章 尾声", slots.headerMiddle)
        assertEquals("23:59 100%", slots.headerRight)
        assertEquals("12/12", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertEquals("120/120", slots.footerRight)
    }

    @Test
    fun `黄金快照07 0pct进度`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 开局",
            time = "00:00",
            battery = 0,
            page = "1",
            totalPages = "320",
            readProgress = "0%",
            chapter = "1",
            totalChapters = "120",
            remain = "剩 999 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 开局", slots.headerMiddle)
        assertEquals("00:00 0%", slots.headerRight)
        assertEquals("1/320", slots.footerLeft)
        assertEquals("0%", slots.footerMiddle)
        assertEquals("1/120 剩 999 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照08 剩余0分钟落空`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340", slots.footerRight)
    }

    @Test
    fun `黄金快照09 剩余999分钟`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 999 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 999 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照10 电量0`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 0,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 0%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照11 电量100`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 100,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 100%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照12 电量负一哨兵`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = -1,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照13 章节名40字`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照14 书名60字`() {
        val values = ReaderInfoValues(
            bookName = "梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照15 时间00：00`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "00:00",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("00:00 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照16 时间23：59`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "23:59",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("23:59 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照17 里程3／340`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "12:00",
            battery = 56,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("12:00 56%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340", slots.footerRight)
    }

    @Test
    fun `黄金快照18 电量越界150夹取100`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 150,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 100%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照19 电量负五落空`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = -5,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照20 总页数未完成带波浪号`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "~12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/~12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照21 章节名空书名有值`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照22 时间空电量有值`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照23 时间空电量负一`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "",
            battery = -1,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照24 页码空总数有`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照25 页码有总数空`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照26 里程空剩余有`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "",
            totalChapters = "",
            remain = "剩 5 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("剩 5 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照27 里程空剩余空`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "",
            totalChapters = "",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照28 进度50pct标准`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "50%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("50%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照29 单页1／1满电0电量0`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章",
            time = "12:00",
            battery = 0,
            page = "1",
            totalPages = "1",
            readProgress = "100%",
            chapter = "1",
            totalChapters = "1",
            remain = "剩 1 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章", slots.headerMiddle)
        assertEquals("12:00 0%", slots.headerRight)
        assertEquals("1/1", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertEquals("剩 1 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照30 9999页0pct电量负一`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第二章",
            time = "23:59",
            battery = -1,
            page = "9999",
            totalPages = "9999",
            readProgress = "0%",
            chapter = "12",
            totalChapters = "340",
            remain = "剩 30 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第二章", slots.headerMiddle)
        assertEquals("23:59", slots.headerRight)
        assertEquals("9999/9999", slots.footerLeft)
        assertEquals("0%", slots.footerMiddle)
        assertEquals("12/340 剩 30 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照31 里程1／1`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "1",
            totalChapters = "1",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照32 里程999／999`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "999",
            totalChapters = "999",
            remain = "剩 8 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("999/999 剩 8 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照33 时间12：00标准`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "12:00",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("12:00 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照34 只有时间`() {
        val values = ReaderInfoValues(
            bookName = "",
            chapterTitle = "",
            time = "08:30",
            battery = -1,
            page = "",
            totalPages = "",
            readProgress = "",
            chapter = "",
            totalChapters = "",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("08:30", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照35 只有电量`() {
        val values = ReaderInfoValues(
            bookName = "",
            chapterTitle = "",
            time = "",
            battery = 78,
            page = "",
            totalPages = "",
            readProgress = "",
            chapter = "",
            totalChapters = "",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("78%", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照36 只有剩余`() {
        val values = ReaderInfoValues(
            bookName = "",
            chapterTitle = "",
            time = "",
            battery = -1,
            page = "",
            totalPages = "",
            readProgress = "",
            chapter = "",
            totalChapters = "",
            remain = "剩 6 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("剩 6 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照37 组合长书名60加100pct加电量负一`() {
        val values = ReaderInfoValues(
            bookName = "梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦",
            chapterTitle = "第一章 终章",
            time = "23:59",
            battery = -1,
            page = "12",
            totalPages = "12",
            readProgress = "100%",
            chapter = "120",
            totalChapters = "120",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦", slots.headerLeft)
        assertEquals("第一章 终章", slots.headerMiddle)
        assertEquals("23:59", slots.headerRight)
        assertEquals("12/12", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertEquals("120/120", slots.footerRight)
    }

    @Test
    fun `黄金快照38 组合长章节40加0pct加剩余空`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风",
            time = "00:00",
            battery = 0,
            page = "1",
            totalPages = "320",
            readProgress = "0%",
            chapter = "1",
            totalChapters = "120",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风", slots.headerMiddle)
        assertEquals("00:00 0%", slots.headerRight)
        assertEquals("1/320", slots.footerLeft)
        assertEquals("0%", slots.footerMiddle)
        assertEquals("1/120", slots.footerRight)
    }

    @Test
    fun `黄金快照39 组合9999页加里程3／340加23：59`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第三章 远行",
            time = "23:59",
            battery = 56,
            page = "9999",
            totalPages = "9999",
            readProgress = "87%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 66 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第三章 远行", slots.headerMiddle)
        assertEquals("23:59 56%", slots.headerRight)
        assertEquals("9999/9999", slots.footerLeft)
        assertEquals("87%", slots.footerMiddle)
        assertEquals("3/340 剩 66 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照40 组合单页1／1加00：00加电量0`() {
        val values = ReaderInfoValues(
            bookName = "短篇集",
            chapterTitle = "一页",
            time = "00:00",
            battery = 0,
            page = "1",
            totalPages = "1",
            readProgress = "100%",
            chapter = "1",
            totalChapters = "1",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("短篇集", slots.headerLeft)
        assertEquals("一页", slots.headerMiddle)
        assertEquals("00:00 0%", slots.headerRight)
        assertEquals("1/1", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照41 组合满值长文本`() {
        val values = ReaderInfoValues(
            bookName = "梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦",
            chapterTitle = "风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风",
            time = "23:59",
            battery = 100,
            page = "9999",
            totalPages = "9999",
            readProgress = "100%",
            chapter = "999",
            totalChapters = "999",
            remain = "剩 999 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦梦", slots.headerLeft)
        assertEquals("风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风风", slots.headerMiddle)
        assertEquals("23:59 100%", slots.headerRight)
        assertEquals("9999/9999", slots.footerLeft)
        assertEquals("100%", slots.footerMiddle)
        assertEquals("999/999 剩 999 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照42 组合全空数据加电量负二加剩余空`() {
        val values = ReaderInfoValues(
            bookName = "",
            chapterTitle = "",
            time = "",
            battery = -2,
            page = "",
            totalPages = "",
            readProgress = "0%",
            chapter = "",
            totalChapters = "",
            remain = "",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("", slots.headerMiddle)
        assertEquals("", slots.headerRight)
        assertEquals("", slots.footerLeft)
        assertEquals("0%", slots.footerMiddle)
        assertEquals("", slots.footerRight)
    }

    @Test
    fun `黄金快照43 电量101夹取100`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第一章 风起",
            time = "08:30",
            battery = 101,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第一章 风起", slots.headerMiddle)
        assertEquals("08:30 100%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

    @Test
    fun `黄金快照44 章节名含空格`() {
        val values = ReaderInfoValues(
            bookName = "红楼梦",
            chapterTitle = "第三章 林下风致",
            time = "08:30",
            battery = 78,
            page = "3",
            totalPages = "12",
            readProgress = "25%",
            chapter = "3",
            totalChapters = "340",
            remain = "剩 25 分钟",
        )
        val slots = InkChromeSix.assemble(
            bindings = goldenBindings(),
            values = values,
            chapterReady = true,
        )
        assertEquals("红楼梦", slots.headerLeft)
        assertEquals("第三章 林下风致", slots.headerMiddle)
        assertEquals("08:30 78%", slots.headerRight)
        assertEquals("3/12", slots.footerLeft)
        assertEquals("25%", slots.footerMiddle)
        assertEquals("3/340 剩 25 分钟", slots.footerRight)
    }

}
