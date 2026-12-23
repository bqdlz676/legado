package io.legado.app.ui.main.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发现页纯 JVM 映射层单测：书籍→卡片、进度格式化、分组排序、空态裁决、书源摘要逐条核对。
 * 不引 Android 类、不拉起 Compose 运行时。
 */
class ExploreMappersTest {

    private fun row(
        bookUrl: String,
        name: String = "",
        author: String = "",
        group: Long = 0L,
        durChapterIndex: Int = 0,
        totalChapterNum: Int = 0,
        durChapterTitle: String? = null,
        durChapterTime: Long = 0L,
    ) = BookRow(
        bookUrl = bookUrl,
        name = name,
        author = author,
        group = group,
        durChapterIndex = durChapterIndex,
        totalChapterNum = totalChapterNum,
        durChapterTitle = durChapterTitle,
        durChapterTime = durChapterTime,
    )

    // ─────────────────────────── 进度换算 ───────────────────────────

    @Test
    fun `progressOf 总章数未知回落 0`() {
        assertEquals(0f, ExploreMappers.progressOf(3, 0), 0f)
        assertEquals(0f, ExploreMappers.progressOf(3, -1), 0f)
    }

    @Test
    fun `progressOf 进度夹在 0 到 1`() {
        assertEquals(0.5f, ExploreMappers.progressOf(1, 4), 0.001f)
        assertEquals(1f, ExploreMappers.progressOf(5, 3), 0.001f)
    }

    @Test
    fun `percentText 未读与百分比文案`() {
        assertEquals("未读", ExploreMappers.percentText(0f))
        assertEquals("未读", ExploreMappers.percentText(-0.2f))
        assertEquals("50%", ExploreMappers.percentText(0.5f))
        assertEquals("100%", ExploreMappers.percentText(1f))
    }

    // ─────────────────────────── 继续阅读映射 ───────────────────────────

    @Test
    fun `continueReading 按最近阅读时间倒序并截断`() {
        val books = listOf(
            row("u1", name = "春秋", durChapterTime = 100),
            row("u2", name = "左传", durChapterTime = 300),
            row("u3", name = "史记", durChapterTime = 200),
            row("u4", name = "汉书", durChapterTime = 400),
        )
        val result = ExploreMappers.continueReading(books, max = 2)
        assertEquals(listOf("汉书", "左传"), result.map { it.title })
    }

    @Test
    fun `条目字段兜底 空白书名作者与章节标题缺省`() {
        val mapped = ExploreMappers.toContinueReadingBook(
            row("u1", name = "  ", author = "", durChapterTitle = null),
        )
        assertEquals("无名卷", mapped.title)
        assertEquals("佚名", mapped.author)
        assertEquals("未起读", mapped.chapterText)
    }

    // ─────────────────────────── 分组装配 ───────────────────────────

    @Test
    fun `位掩码命中判定 非用户分组与未命中都不算归属`() {
        assertFalse(ExploreMappers.belongsToGroup(1L, 0L))
        assertFalse(ExploreMappers.belongsToGroup(1L, -1L))
        assertFalse(ExploreMappers.belongsToGroup(1L, 2L))
        assertTrue(ExploreMappers.belongsToGroup(3L, 1L))
    }

    @Test
    fun `分组按 order 升序 空分组剔除 组内书截断`() {
        val groups = listOf(
            GroupRow(groupId = 1L, name = "经部", order = 1),
            GroupRow(groupId = 2L, name = "史部", order = 0),
            GroupRow(groupId = 4L, name = "空组", order = 2),
        )
        val books = listOf(
            row("a", name = "春秋", group = 1L, durChapterTime = 100),
            row("b", name = "左传", group = 1L, durChapterTime = 90),
            row("c", name = "史记", group = 2L, durChapterTime = 80),
            row("d", name = "汉书", group = 3L, durChapterTime = 70),
        )
        val result = ExploreMappers.buildGroups(groups, books, maxBooksPerGroup = 1)

        assertEquals(listOf("史部", "经部"), result.map { it.name })
        val history = result.first { it.name == "史部" }
        assertEquals(2, history.bookCount)
        assertEquals(1, history.books.size)
        val classic = result.first { it.name == "经部" }
        assertEquals(1, classic.books.size)
        assertEquals("春秋", classic.books.first().title)
    }

    // ─────────────────────────── 书源摘要 ───────────────────────────

    @Test
    fun `书源摘要 启用数 可发现数 最近更新取最大值`() {
        val summary = ExploreMappers.sourceSummary(
            listOf(
                SourceRow(enabled = true, enabledExplore = true, lastUpdateTime = 1000L),
                SourceRow(enabled = true, enabledExplore = false, lastUpdateTime = 5000L),
                SourceRow(enabled = false, enabledExplore = true, lastUpdateTime = 9000L),
            ),
        )
        assertEquals(2, summary.enabledSourceCount)
        assertEquals(1, summary.enabledExploreCount)
        assertEquals(5000L, summary.latestUpdateTime)
    }

    @Test
    fun `无书源时摘要归零 时间为 0`() {
        val summary = ExploreMappers.sourceSummary(emptyList())
        assertEquals(0, summary.enabledSourceCount)
        assertEquals(0, summary.enabledExploreCount)
        assertEquals(0L, summary.latestUpdateTime)
    }

    // ─────────────────────────── 空态裁决 ───────────────────────────

    @Test
    fun `整页空态只在书架无书且无分组时成立`() {
        assertTrue(ExploreMappers.isPageEmpty(emptyList(), emptyList()))
        assertFalse(
            ExploreMappers.isPageEmpty(
                listOf(ExploreMappers.toContinueReadingBook(row("u1", name = "春秋"))),
                emptyList(),
            ),
        )
        assertFalse(
            ExploreMappers.isPageEmpty(
                emptyList(),
                listOf(ShelfGroupCard(1L, "经部", 1, emptyList())),
            ),
        )
    }
}
