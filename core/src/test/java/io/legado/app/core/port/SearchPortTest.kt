package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住单页检索口径、超时部分结果分支与字段单位 / 参数顺序；
 * 不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class SearchPortTest {

    /** 内存桩：记录入参；[timedOut] 模拟一路超时，只回采首条并置 partial=true。 */
    private class FakeSearch(
        private val hits: List<SearchHit>,
        private val timedOut: Boolean = false,
    ) : SearchPort {

        val calls = mutableListOf<Triple<String, String, Int>>()

        override fun query(q: String, scope: String, page: Int): SearchPage {
            calls.add(Triple(q, scope, page))
            val items = if (timedOut) hits.take(1) else hits
            return SearchPage(items = items, page = page, partial = timedOut)
        }
    }

    private fun sampleHits(): List<SearchHit> = listOf(
        SearchHit("book-1", "星河彼岸", "作者甲"),
        SearchHit("book-2", "长夜余火", "作者乙"),
        SearchHit("book-3", "深渊回响", "作者丙"),
    )

    // ---- 正常口径 ----

    @Test
    fun `query returns collected items`() {
        val port = FakeSearch(sampleHits())
        val page = port.query("星河", "default", 1)
        assertEquals(3, page.items.size)
    }

    @Test
    fun `page number roundtrips through query`() {
        val port = FakeSearch(sampleHits())
        val page = port.query("词", "default", 4)
        assertEquals(4, page.page)
    }

    @Test
    fun `normal empty result keeps partial false`() {
        val port = FakeSearch(emptyList())
        val page = port.query("无结果", "default", 1)
        assertTrue(page.items.isEmpty())
        assertFalse(page.partial)
    }

    @Test
    fun `hit fields roundtrip through result`() {
        val port = FakeSearch(sampleHits())
        val hit = port.query("星河", "default", 1).items.first()
        assertEquals("book-1", hit.bookId)
        assertEquals("星河彼岸", hit.title)
        assertEquals("作者甲", hit.author)
    }

    @Test
    fun `scope passes through into recorded call`() {
        val port = FakeSearch(sampleHits())
        port.query("词", "origin-group", 1)
        assertEquals("origin-group", port.calls.first().second)
    }

    // ---- 边界口径 ----

    @Test
    fun `timeout branch marks page partial`() {
        val port = FakeSearch(sampleHits(), timedOut = true)
        val page = port.query("词", "default", 1)
        assertTrue(page.partial)
    }

    @Test
    fun `timeout branch keeps collected partial items`() {
        val port = FakeSearch(sampleHits(), timedOut = true)
        val page = port.query("词", "default", 1)
        assertEquals(1, page.items.size)
        assertEquals("book-1", page.items.first().bookId)
    }

    @Test
    fun `empty query is retained without throwing`() {
        val port = FakeSearch(sampleHits())
        val page = port.query("", "default", 1)
        assertEquals(1, page.page)
    }

    @Test
    fun `first page number is retained`() {
        val port = FakeSearch(sampleHits())
        val page = port.query("词", "default", 1)
        assertEquals(1, page.page)
    }

    @Test
    fun `unknown scope is retained unchanged`() {
        val port = FakeSearch(sampleHits())
        port.query("词", "ghost-scope", 2)
        assertEquals("ghost-scope", port.calls.first().second)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `query argument order is q then scope then page`() {
        val port = FakeSearch(sampleHits())
        port.query("关键词", "scope-x", 3)
        val (q, scope, page) = port.calls.first()
        assertEquals("关键词", q)
        assertEquals("scope-x", scope)
        assertEquals(3, page)
    }

    @Test
    fun `search page positional order is items page partial`() {
        val page = SearchPage(emptyList(), 2, partial = true)
        assertEquals(2, page.page)
        assertTrue(page.partial)
    }

    @Test
    fun `search hit positional order is bookId title author`() {
        val hit = SearchHit("b-9", "书名", "作者")
        assertEquals("b-9", hit.bookId)
        assertEquals("书名", hit.title)
        assertEquals("作者", hit.author)
    }

    @Test
    fun `partial flag is explicit boolean normal page false`() {
        val port = FakeSearch(sampleHits())
        assertFalse(port.query("词", "default", 1).partial)
    }

    @Test
    fun `page is a one based page scalar not array subscript`() {
        val port = FakeSearch(sampleHits())
        val page = port.query("词", "default", 1)
        assertTrue(page.page >= 1)
    }
}
