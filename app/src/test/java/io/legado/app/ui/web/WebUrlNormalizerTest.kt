package io.legado.app.ui.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WebUrlNormalizer] 纯函数单测：逐 sealed 分支与六类边界推演相对路径补全、查询参数去重、
 * 锚点剥离、协议白名单拒绝与确定序。纯 JVM，不引平台 / 视图类型；断言都打到状态类型、
 * 归一地址、同页标记与拒绝原因码，可失败。
 */
class WebUrlNormalizerTest {

    private fun normalize(base: String?, reference: String): WebUrlState =
        WebUrlNormalizer.normalize(base, reference)

    private fun normalized(state: WebUrlState): WebUrlState.Normalized =
        state as WebUrlState.Normalized

    private fun rejected(state: WebUrlState): WebUrlState.Rejected =
        state as WebUrlState.Rejected

    @Test
    fun `relative path completed against base directory`() {
        val state = normalize("https://example.com/a/b/c.html", "next.html")
        val result = normalized(state)
        assertEquals("https://example.com/a/b/next.html", result.url)
        assertFalse(result.samePage)
    }

    @Test
    fun `parent segment resolved within base path`() {
        val state = normalize("https://example.com/a/b/c.html", "../d.html")
        val result = normalized(state)
        assertEquals("https://example.com/a/d.html", result.url)
    }

    @Test
    fun `root relative path uses base host`() {
        val state = normalize("https://example.com/a/b/c.html", "/book/2.html")
        val result = normalized(state)
        assertEquals("https://example.com/book/2.html", result.url)
    }

    @Test
    fun `absolute https reference passes through`() {
        val state = normalize("https://example.com/a/", "https://other.com/x")
        val result = normalized(state)
        assertEquals("https://other.com/x", result.url)
        assertFalse(result.samePage)
    }

    @Test
    fun `absolute http reference allowed`() {
        val state = normalize("https://example.com/a/", "http://other.com/y")
        val result = normalized(state)
        assertEquals("http://other.com/y", result.url)
    }

    @Test
    fun `javascript scheme rejected`() {
        val state = normalize("https://example.com/", "javascript:alert(1)")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.SCHEME_NOT_ALLOWED, result.reason)
    }

    @Test
    fun `data scheme rejected`() {
        val state = normalize("https://example.com/", "data:text/plain,hello")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.SCHEME_NOT_ALLOWED, result.reason)
    }

    @Test
    fun `file scheme rejected`() {
        val state = normalize("https://example.com/", "file:///etc/passwd")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.SCHEME_NOT_ALLOWED, result.reason)
    }

    @Test
    fun `empty base rejected`() {
        val state = normalize("", "next.html")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.EMPTY_BASE, result.reason)
    }

    @Test
    fun `blank reference rejected`() {
        val state = normalize("https://example.com/", "   ")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.EMPTY_REFERENCE, result.reason)
    }

    @Test
    fun `whitespace in reference rejected`() {
        val state = normalize("https://example.com/", "next page.html")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.CONTAINS_WHITESPACE, result.reason)
    }

    @Test
    fun `whitespace in base rejected`() {
        val state = normalize("https://example .com/", "next.html")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.CONTAINS_WHITESPACE, result.reason)
    }

    @Test
    fun `parent escape beyond root rejected`() {
        val state = normalize("https://example.com/a/b.html", "../../../x.html")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.ESCAPES_ROOT, result.reason)
    }

    @Test
    fun `duplicate query same value deduplicated`() {
        val state = normalize("https://example.com/list?page=1&page=1", "next.html")
        val result = normalized(state)
        assertEquals("https://example.com/next.html?page=1", result.url)
    }

    @Test
    fun `duplicate query different value rejected`() {
        val state = normalize("https://example.com/", "list?page=1&page=2")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.CONFLICTING_QUERY_PARAM, result.reason)
    }

    @Test
    fun `fragment only reference treated as same page`() {
        val state = normalize("https://example.com/list?page=3", "#comment-3")
        val result = normalized(state)
        assertTrue(result.samePage)
        assertEquals("https://example.com/list?page=3", result.url)
    }

    @Test
    fun `fragment in reference stripped not same page`() {
        val state = normalize("https://example.com/a.html", "b.html#sec")
        val result = normalized(state)
        assertFalse(result.samePage)
        assertEquals("https://example.com/b.html", result.url)
    }

    @Test
    fun `protocol relative reference inherits base scheme`() {
        val state = normalize("https://example.com/a/", "//cdn.example.com/x")
        val result = normalized(state)
        assertEquals("https://cdn.example.com/x", result.url)
    }

    @Test
    fun `invalid base rejected`() {
        val state = normalize("ftp://example.com", "next.html")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.INVALID_BASE, result.reason)
    }

    @Test
    fun `normalization is deterministic`() {
        val first = normalized(normalize("https://example.com/a/", "list?page=2#top"))
        val second = normalized(normalize("https://example.com/a/", "list?page=2#top"))
        assertEquals(first.url, second.url)
        assertEquals(first.samePage, second.samePage)
    }

    @Test
    fun `reference query replaces base query`() {
        val state = normalize("https://example.com/list?old=1", "list?new=2")
        val result = normalized(state)
        assertEquals("https://example.com/list?new=2", result.url)
    }

    @Test
    fun `base query kept when reference has no query`() {
        val state = normalize("https://example.com/list?page=2", "next.html")
        val result = normalized(state)
        assertEquals("https://example.com/next.html?page=2", result.url)
    }

    @Test
    fun `current segment dot normalized`() {
        val state = normalize("https://example.com/a/", "./b.html")
        val result = normalized(state)
        assertEquals("https://example.com/a/b.html", result.url)
    }

    @Test
    fun `uppercase dangerous scheme rejected`() {
        val state = normalize("https://example.com/", "JAVASCRIPT:alert(1)")
        val result = rejected(state)
        assertEquals(WebUrlRejectReason.SCHEME_NOT_ALLOWED, result.reason)
    }
}
