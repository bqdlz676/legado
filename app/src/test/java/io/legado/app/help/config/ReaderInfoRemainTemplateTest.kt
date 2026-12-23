package io.legado.app.help.config

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `{剩余时长}` 占位符单测（离线 JVM，不触 Android / ReadBook）。
 *
 * 覆盖：有值上屏、空值空态、与既有占位符混排、`placeholders` 列表含新常量且原 11 个顺序不变、
 * 缺省 remain 下旧 11 占位符回归、未知 / 畸形 / 嵌套大括号规则不被新分支改动。
 */
class ReaderInfoRemainTemplateTest {

    private fun values(remain: String = "") = ReaderInfoValues(
        bookName = "Book",
        chapterTitle = "Chapter",
        time = "12:34",
        battery = 85,
        page = "2",
        totalPages = "10",
        readProgress = "35.2%",
        chapter = "3",
        totalChapters = "20",
        remain = remain,
    )

    @Test
    fun `剩余时长有值时原样上屏`() {
        assertEquals(
            listOf(ReaderInfoPart.Text("剩 3 分钟")),
            ReaderInfoTemplate.parse("{剩余时长}", values(remain = "剩 3 分钟")),
        )
    }

    @Test
    fun `剩余时长空值时空态不落字不残留占位符`() {
        assertEquals(emptyList<ReaderInfoPart>(), ReaderInfoTemplate.parse("{剩余时长}", values()))
        assertEquals(
            listOf(ReaderInfoPart.Text("剩 ")),
            ReaderInfoTemplate.parse("剩 {剩余时长}", values()),
        )
    }

    @Test
    fun `剩余时长与既有占位符混排`() {
        assertEquals(
            listOf(ReaderInfoPart.Text("2/10 剩 3 分钟")),
            ReaderInfoTemplate.parse(
                "{页码}/{总页数} {剩余时长}",
                values(remain = "剩 3 分钟"),
            ),
        )
        assertEquals(
            listOf(ReaderInfoPart.Text("Book · 剩 12 分钟")),
            ReaderInfoTemplate.parse(
                "{书名} · {剩余时长}",
                values(remain = "剩 12 分钟"),
            ),
        )
    }

    @Test
    fun `placeholders 列表含新常量 原 11 个顺序不变`() {
        val expectedPlaceholders = listOf(
            ReaderInfoTemplate.BOOK_NAME,
            ReaderInfoTemplate.CHAPTER_TITLE,
            ReaderInfoTemplate.TIME,
            ReaderInfoTemplate.BATTERY,
            ReaderInfoTemplate.BATTERY_ICON,
            ReaderInfoTemplate.BATTERY_NUMBER_ICON,
            ReaderInfoTemplate.PAGE,
            ReaderInfoTemplate.TOTAL_PAGES,
            ReaderInfoTemplate.READ_PROGRESS,
            ReaderInfoTemplate.CHAPTER,
            ReaderInfoTemplate.TOTAL_CHAPTERS,
            ReaderInfoTemplate.REMAIN,
        )
        // 全表等值已同时钉住条目数（12）与 REMAIN 成员归属，size / contains 两条可由其推出，不再重复断言。
        assertEquals(expectedPlaceholders, ReaderInfoTemplate.placeholders)
    }

    @Test
    fun `缺省 remain 下既有 11 个占位符回归不变`() {
        assertEquals(
            listOf(ReaderInfoPart.Text("Book|Chapter|12:34|85%|2|10|35.2%|3|20")),
            ReaderInfoTemplate.parse(
                "{书名}|{章节}|{时间}|{电量}|{页码}|{总页数}|{阅读进度}|{章节序号}|{章节总数}",
                values(),
            ),
        )
    }

    @Test
    fun `未知与畸形占位符规则不被新分支改动`() {
        assertEquals(
            listOf(ReaderInfoPart.Text("{未知} {剩余时长")),
            ReaderInfoTemplate.parse("{未知} {剩余时长", values(remain = "剩 3 分钟")),
        )
        assertEquals(
            listOf(ReaderInfoPart.Text("{{剩余时长}}")),
            ReaderInfoTemplate.parse("{{剩余时长}}", values(remain = "剩 3 分钟")),
        )
        assertEquals(
            listOf(ReaderInfoPart.Text("{outer{剩余时长}}")),
            ReaderInfoTemplate.parse("{outer{剩余时长}}", values(remain = "剩 3 分钟")),
        )
    }

    @Test
    fun `空模板仍然没有任何 parts`() {
        assertEquals(emptyList<ReaderInfoPart>(), ReaderInfoTemplate.parse("", values()))
    }
}
