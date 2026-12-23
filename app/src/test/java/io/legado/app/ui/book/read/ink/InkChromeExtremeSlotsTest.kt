package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 极端槽位 / 进度门禁 / 空值占位符 / 剩余时长口径纯函数单测（离线 JVM）。
 *
 * 覆盖维度：
 *  - 六槽全满 + 60 字超长书名 + 99999/99999 超大页码：六槽均有字、数字原样上屏，
 *    窄槽预截断短于原串，单行约束不放大行数；overflow=Clip 时不预截断。
 *  - 进度门禁两态（`gateHeaderProgress` / `gateFooterProgress`）× 章就绪两态的
 *    4 组组合语义：页眉按槽门禁、页脚按整行门禁；门禁关闭回退旧行为。
 *  - 空值 / 缺章节 / 页码 0：渲染不抛异常，不产出 `null` / `NaN` 字样。
 *  - `{剩余时长}`：<=0 口径在渲染侧钉住——空标签落空串，混排只留前缀，不造假
 *    "0 分钟" 字样；分钟数格式化本身在基线 `InkChromeCore.remainLabel`（桶快照未含），
 *    疑点见 `未闭合.md`。
 */
class InkChromeExtremeSlotsTest {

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
        remain: String = "",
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

    /** 六槽全满：页眉 书名 | 章节 | 时间；页脚 页码/总页 | 进度 | 章节序号/总数 + 剩余。 */
    private fun fullBindings() = InkChromeSix.bindingsOf(
        headerLeft = 7,
        headerLeftTemplate = "{书名}",
        headerMiddle = 1,
        headerMiddleTemplate = "{章节}",
        headerRight = 0,
        headerRightTemplate = "{时间}",
        footerLeft = 4,
        footerLeftTemplate = "{页码}/{总页数}",
        footerMiddle = 5,
        footerMiddleTemplate = "{阅读进度}",
        footerRight = 6,
        footerRightTemplate = "{章节序号}/{章节总数} {剩余时长}",
    )

    @Test
    fun `六槽全满 60 字书名与超大页码 装配六槽均有字`() {
        val slots = InkChromeSix.assemble(
            fullBindings(),
            values(
                bookName = "木".repeat(60),
                chapterTitle = "第三百二十章 风过林下的松涛与长亭古道",
                page = "99999",
                totalPages = "99999",
                readProgress = "100%",
                chapter = "999",
                totalChapters = "9999",
                remain = "剩 1 分钟",
                time = "23:59",
            ),
            headerMode = HeaderMode.SHOW,
            footerMode = FooterMode.SHOW,
            statusBarVisible = false,
            chapterReady = true,
        )
        assertTrue(slots.headerVisible)
        assertTrue(slots.footerVisible)
        listOf(
            slots.headerLeft, slots.headerMiddle, slots.headerRight,
            slots.footerLeft, slots.footerMiddle, slots.footerRight,
        ).forEach { assertTrue("六槽不得落空: $it", it.isNotEmpty()) }
    }

    @Test
    fun `超大页码 99999 99999 原样上屏 不千分位不丢数字`() {
        val slots = InkChromeSix.assemble(
            fullBindings(),
            values(
                bookName = "木".repeat(60),
                page = "99999",
                totalPages = "99999",
                chapter = "999",
                totalChapters = "9999",
                remain = "剩 1 分钟",
            ),
            headerMode = HeaderMode.SHOW,
            footerMode = FooterMode.SHOW,
            statusBarVisible = false,
            chapterReady = true,
        )
        assertEquals("99999/99999", slots.footerLeft)
        assertEquals("999/9999 剩 1 分钟", slots.footerRight)
    }

    @Test
    fun `超长书名窄槽预截断 结果短于原串 单行约束不放大行数`() {
        val title = "木".repeat(60)
        val ellipsized = InkChromeLayout.preTruncatedText(
            text = title,
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = true,
            fontScale = 1.3f,
        )
        assertNotNull(ellipsized)
        assertTrue(ellipsized != null && ellipsized.length < title.length)
        assertEquals(1, InkChromeLayout.slotMaxLines(ChromeTextStyle(maxLines = 1)))

        val clipped = InkChromeLayout.preTruncatedText(
            text = title,
            slotWidthDp = 40f,
            fontSizeSp = 12f,
            overflowEllipsis = false,
            fontScale = 1f,
        )
        assertNull(clipped)
    }

    @Test
    fun `门禁矩阵 页眉门禁开 章就绪 进度槽上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 5, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertEquals("25%", slots.headerLeft)
    }

    @Test
    fun `门禁矩阵 页眉门禁开 章未就绪 进度槽落空 时间槽照显`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 5, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = "{时间}",
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings, values(),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
        )
        assertEquals("", slots.headerLeft)
        assertEquals("08:30", slots.headerRight)
    }

    @Test
    fun `门禁矩阵 页眉门禁关 章未就绪 进度槽原样上屏 回退旧行为`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 5, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
            gateHeaderProgress = false,
        )
        assertEquals("0%", slots.headerLeft)
    }

    @Test
    fun `门禁矩阵 页脚门禁开 章未就绪 整行不可见 槽文本保留`() {
        val slots = InkChromeSix.assemble(
            fullBindings(), values(readProgress = "0%", page = "0", totalPages = "0"),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
        )
        assertFalse(slots.footerVisible)
        assertEquals("0%", slots.footerMiddle)
        assertEquals("0/0", slots.footerLeft)
    }

    @Test
    fun `门禁矩阵 页脚门禁关 章未就绪 行可见 进度槽落空 时间槽照显`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{时间}",
            footerMiddle = 5, footerMiddleTemplate = "{阅读进度}",
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
            gateFooterProgress = false,
        )
        assertTrue(slots.footerVisible)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
    }

    @Test
    fun `门禁矩阵 两开关交叉 页眉开页脚关 各按各口径`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 5, headerLeftTemplate = "{阅读进度}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = "{时间}",
            footerMiddle = 5, footerMiddleTemplate = "{阅读进度}",
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(
            bindings, values(readProgress = "0%"),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = false,
            gateHeaderProgress = true,
            gateFooterProgress = false,
        )
        assertEquals("", slots.headerLeft)
        assertTrue(slots.footerVisible)
        assertEquals("08:30", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
    }

    @Test
    fun `空值占位符 书名章节页码全空 渲染不产 null 与 NaN 字样`() {
        val empty = ReaderInfoValues(battery = 0)
        val templates = listOf(
            ReaderInfoTemplate.BOOK_NAME,
            ReaderInfoTemplate.CHAPTER_TITLE,
            ReaderInfoTemplate.PAGE,
            ReaderInfoTemplate.TOTAL_PAGES,
            ReaderInfoTemplate.READ_PROGRESS,
            ReaderInfoTemplate.CHAPTER,
            ReaderInfoTemplate.TOTAL_CHAPTERS,
            ReaderInfoTemplate.REMAIN,
            ReaderInfoTemplate.TIME,
            ReaderInfoTemplate.BATTERY,
        )
        templates.forEach { template ->
            val out = InkChromeSix.renderTemplate(template, empty)
            assertFalse("模板 $template 不得产出 null: $out", out.contains("null"))
            assertFalse("模板 $template 不得产出 NaN: $out", out.contains("NaN"))
        }
    }

    @Test
    fun `页码 0 总页 0 缺章节 未就绪门禁落空 不落孤立 0 字样`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 1, footerLeftTemplate = "{章节序号}",
            footerMiddle = 5, footerMiddleTemplate = "{阅读进度}",
            footerRight = 4, footerRightTemplate = "{页码}/{总页数}",
        )
        val slots = InkChromeSix.assemble(
            bindings,
            values(
                chapter = "",
                totalChapters = "",
                page = "0",
                totalPages = "0",
                readProgress = "0%",
            ),
            headerMode = HeaderMode.SHOW,
            footerMode = FooterMode.SHOW,
            statusBarVisible = false,
            chapterReady = false,
            gateFooterProgress = false,
        )
        assertEquals("", slots.footerLeft)
        assertEquals("", slots.footerMiddle)
        assertEquals("", slots.footerRight)
        assertFalse(slots.footerMiddle.contains("0%"))
        assertFalse(slots.footerRight.contains("0/0"))
        // 直渲原始真值：页码 0 / 总页 0 只产出 "0/0" 串，不产 null / NaN。
        val rawPage = InkChromeSix.renderTemplate(
            ReaderInfoTemplate.PAGE + "/" + ReaderInfoTemplate.TOTAL_PAGES,
            values(page = "0", totalPages = "0"),
        )
        assertEquals("0/0", rawPage)
        assertFalse(rawPage.contains("null"))
        assertFalse(rawPage.contains("NaN"))
    }

    @Test
    fun `剩余时长空标签 纯 remain 槽落空串 混排只留前缀`() {
        assertEquals("", InkChromeSix.renderTemplate(ReaderInfoTemplate.REMAIN, values()))
        assertEquals("剩 ", InkChromeSix.renderTemplate("剩 {剩余时长}", values()))
    }

    @Test
    fun `剩余时长空标签上屏为空 不造假 0 分钟 字样`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 6, footerRightTemplate = "{剩余时长}",
        )
        val slots = InkChromeSix.assemble(
            bindings, values(remain = ""),
            headerMode = HeaderMode.SHOW, footerMode = FooterMode.SHOW,
            statusBarVisible = false, chapterReady = true,
        )
        assertEquals("", slots.footerRight)
        assertFalse(slots.footerVisible)
        val rendered = InkChromeSix.renderTemplate(ReaderInfoTemplate.REMAIN, values(remain = ""))
        assertFalse(rendered.contains("0分钟"))
        assertFalse(rendered.contains("0 分钟"))
        assertEquals("", rendered)
    }
}
