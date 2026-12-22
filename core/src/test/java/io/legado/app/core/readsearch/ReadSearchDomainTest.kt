package io.legado.app.core.readsearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * READ-SEARCH-01 书内分域搜索内核测试。
 * 断言：四域过滤正确；空选域回落正文；历史可清除且清空为空态；历史去重；索引缺失回退正文子串。
 * 纯 JVM，不依赖 Android 类。
 */
class ReadSearchDomainTest {

    private fun hit(domain: ReadSearchDomain) = ReadSearchHit(
        domain = domain,
        bookKey = "书A",
        chapterIndex = 3,
        anchorText = "锚点",
        contextSnippet = "上下文",
    )

    @Test
    fun `filter by selected domains`() {
        val hits = ReadSearchDomain.entries.map { hit(it) }
        val notes = ReadSearchKernel.filterByDomain(hits, setOf(ReadSearchDomain.NOTE))
        assertEquals(1, notes.size)
        assertEquals(ReadSearchDomain.NOTE, notes.first().domain)
    }

    @Test
    fun `empty domain selection falls back to body only`() {
        val hits = ReadSearchDomain.entries.map { hit(it) }
        val fallback = ReadSearchKernel.filterByDomain(hits, emptySet())
        assertEquals(1, fallback.size)
        assertEquals(ReadSearchDomain.BODY, fallback.first().domain)
    }

    @Test
    fun `history can be cleared and becomes empty state`() {
        val store = MemoryReadSearchHistoryStore()
        store.add(ReadSearchHistoryEntry("红楼", ReadSearchDomain.BODY, 1L))
        store.add(ReadSearchHistoryEntry("林黛玉", ReadSearchDomain.ANNOTATION, 2L))
        assertEquals(2, store.entries().size)
        store.clear()
        assertTrue(ReadSearchKernel.historyEmpty(store.entries()))
    }

    @Test
    fun `history dedup keeps latest per query and domain`() {
        val entries = listOf(
            ReadSearchHistoryEntry("红楼", ReadSearchDomain.BODY, 1L),
            ReadSearchHistoryEntry("红楼", ReadSearchDomain.BODY, 5L),
            ReadSearchHistoryEntry("红楼", ReadSearchDomain.NOTE, 3L),
            ReadSearchHistoryEntry("  ", ReadSearchDomain.BODY, 4L),
        )
        val deduped = ReadSearchKernel.dedupe(entries)
        assertEquals(2, deduped.size)
        assertEquals(5L, deduped.first().timestamp)
    }

    @Test
    fun `unavailable index falls back to body substring`() {
        val fallback = ReadSearchKernel.fallbackDomains(setOf(ReadSearchDomain.NOTE, ReadSearchDomain.BOOKMARK))
        assertEquals(setOf(ReadSearchDomain.BODY), fallback)
        val bodyUnavailable = ReadSearchKernel.fallbackDomains(setOf(ReadSearchDomain.BODY))
        assertTrue(bodyUnavailable.isEmpty())
    }
}
