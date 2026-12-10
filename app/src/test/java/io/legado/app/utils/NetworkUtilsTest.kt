package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * URL 解析与地址校验的契约守卫。
 *
 * 守的边界：baseUrl 剥掉 path / query / fragment，但保留认证信息、端口、IPv6 与国际化域名；短主机名不吃掉首个路径分隔符；
 * 兼容书源 js 包装串；非法或不支持协议（ftp / httpx / 缺主机）返回 null；相对地址按基址解析、绝对地址直通；
 * IPv4 / IPv6 按段边界判定，越界段不通过。
 */
class NetworkUtilsTest {

    @Test
    fun `base url excludes path query and fragment`() {
        assertEquals(
            "https://example.com",
            NetworkUtils.getBaseUrl("https://example.com/path?q=/next#fragment")
        )
        assertEquals(
            "https://example.com",
            NetworkUtils.getBaseUrl("https://example.com?query=value")
        )
        assertEquals(
            "https://example.com",
            NetworkUtils.getBaseUrl("https://example.com#fragment")
        )
    }

    @Test
    fun `short hosts do not hide the first path separator`() {
        assertEquals("http://a", NetworkUtils.getBaseUrl("http://a/path"))
        assertEquals(
            "https://example.com",
            NetworkUtils.getBaseUrl("https://example.com?next=/path")
        )
    }

    @Test
    fun `authority details are preserved`() {
        assertEquals(
            "https://user:pass@example.com:8443",
            NetworkUtils.getBaseUrl("https://user:pass@example.com:8443/path")
        )
        assertEquals(
            "https://example.com:443",
            NetworkUtils.getBaseUrl("https://example.com:443/path")
        )
        assertEquals(
            "http://[2001:db8::1]:8080",
            NetworkUtils.getBaseUrl("http://[2001:db8::1]:8080/path")
        )
        assertEquals(
            "https://例子.测试",
            NetworkUtils.getBaseUrl("https://例子.测试/path")
        )
        assertEquals(
            "HTTPS://EXAMPLE.COM",
            NetworkUtils.getBaseUrl("HTTPS://EXAMPLE.COM/path")
        )
    }

    @Test
    fun `base url accepts source js wrapper`() {
        assertEquals(
            "https://api.example.com",
            NetworkUtils.getBaseUrl(
                "https://api.example.com@js:'data:bookinfo;base64,SGVsbG8=,{\"type\":\"2\"}'"
            )
        )
    }

    @Test
    fun `invalid and unsupported urls are rejected`() {
        assertNull(NetworkUtils.getBaseUrl(null))
        assertNull(NetworkUtils.getBaseUrl(""))
        assertNull(NetworkUtils.getBaseUrl("ftp://example.com/file"))
        assertNull(NetworkUtils.getBaseUrl("httpx://example.com/path"))
        assertNull(NetworkUtils.getBaseUrl("https:///missing-host"))
        assertNull(NetworkUtils.getBaseUrl("not a url"))
    }

    @Test
    fun `encoded query and form whitelists`() {
        assertTrue(NetworkUtils.encodedQuery("abc-123"))
        assertFalse(NetworkUtils.encodedQuery("a b"))
        assertTrue(NetworkUtils.encodedQuery("%20"))
        assertTrue(NetworkUtils.encodedForm("abc*123"))
        assertFalse(NetworkUtils.encodedForm("a b"))
    }

    @Test
    fun `absolute url resolves relative and passes absolute through`() {
        assertEquals(
            "https://example.com/images/cover.jpg",
            NetworkUtils.getAbsoluteURL("https://example.com/books/1.html", "../images/cover.jpg")
        )
        assertEquals(
            "https://other.com/x.png",
            NetworkUtils.getAbsoluteURL("https://example.com/books/1.html", "https://other.com/x.png")
        )
        assertEquals("/x", NetworkUtils.getAbsoluteURL(null as String?, "  /x "))
    }

    @Test
    fun `ip address validation boundaries`() {
        assertTrue(NetworkUtils.isIPv4Address("192.168.1.1"))
        assertFalse(NetworkUtils.isIPv4Address("256.0.0.1"))
        assertFalse(NetworkUtils.isIPv4Address(null))
        assertFalse(NetworkUtils.isIPv4Address(""))
        assertTrue(NetworkUtils.isIPv6Address("::1"))
        assertFalse(NetworkUtils.isIPv6Address("192.168.1.1"))
    }

    @Test
    fun `domain keeps full host and null on invalid`() {
        assertEquals("www.example.com", NetworkUtils.getDomain("https://www.example.com/a/b"))
        assertNull(NetworkUtils.getSubDomainOrNull("not a url"))
    }
}
