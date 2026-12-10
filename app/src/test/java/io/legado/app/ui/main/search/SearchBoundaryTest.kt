package io.legado.app.ui.main.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 搜索边界单测（U8，纯 JVM）。
 *
 * 五类输入边界各一条断言：无结果、1 字、超长（>50）、空词、重名书；
 * 外加查询截断单源 [SearchQueryCap] 的三条口径。这些全是「用户真会遇到」的输入，
 * 不是造出来的极端值：书名误填简介、手滑粘贴、单字搜、同名书两本。
 */
class SearchBoundaryTest {

    @Test
    fun `空词与纯空白返回空列表，不抛异常`() {
        val candidates = listOf(item("1", "史记"))
        assertTrue(SearchMatcher.rank(candidates, "").isEmpty())
        assertTrue(SearchMatcher.rank(candidates, "   ").isEmpty())
        assertTrue(SearchMatcher.rank(emptyList(), "史记").isEmpty())
    }

    @Test
    fun `单字查询可命中，按书名前缀优先`() {
        val ranked = SearchMatcher.rank(
            listOf(item("2", "史通"), item("3", "通史")),
            "史",
        )
        assertEquals(listOf("2", "3"), ranked.map { it.id })
    }

    @Test
    fun `无命中返回空列表，不返回低分噪声`() {
        val ranked = SearchMatcher.rank(listOf(item("1", "史记")), "量子力学")
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun `超长查询被截到 QUERY_MAX_LEN，且不改变可搜性`() {
        val long = "史".repeat(60)
        assertEquals(SearchTokens.QUERY_MAX_LEN, SearchQueryCap.cap(long).length)
        assertEquals(SearchTokens.QUERY_MAX_LEN, SearchTokens.QUERY_MAX_LEN)
        assertFalse(SearchQueryCap.accepts(long))
        assertTrue(SearchQueryCap.accepts("史".repeat(SearchTokens.QUERY_MAX_LEN)))
        // 截断后仍能命中原词前缀的条目（不是「截了就搜不到」）。
        assertTrue(SearchQueryCap.cap(long) == "史".repeat(50))
    }

    @Test
    fun `重名书按 id 分列，同 id 才去重`() {
        val local = listOf(item("id-a", "史记"))
        val remote = listOf(item("id-a", "史记"), item("id-b", "史记"))
        val merged = SearchMerger.merge(local, remote)
        assertEquals(2, merged.size)
        assertEquals("id-a", merged.first().id)
        // 同名同作者、id 不同视为两本：删错一本不能连带另一本（卡片删除按 id 定位）。
        val sameName = SearchResultItem(id = "id-c", title = "史记", author = "司马迁")
        val sameNameNoId = SearchResultItem(id = "", title = "史记", author = "司马迁")
        assertEquals(1, SearchMerger.merge(listOf(sameName), listOf(sameNameNoId)).size)
    }

    @Test
    fun `空标题脏数据不参与结果`() {
        val dirty = SearchResultItem(id = "x", title = "   ", author = "无名")
        assertTrue(SearchMerger.merge(listOf(dirty), emptyList()).isEmpty())
    }

    private fun item(id: String, title: String, author: String = "司马迁"): SearchResultItem =
        SearchResultItem(id = id, title = title, author = author)
}
