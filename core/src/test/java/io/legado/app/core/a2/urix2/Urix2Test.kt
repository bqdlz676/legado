package io.legado.app.core.a2.urix2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * urix2 三包件（UriParser / UrlNormalizer / UriStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：缺 scheme 补 http 标 assumed；端口越界钳制标 clamped；
 * 空串 / 缺主机 / 端口不可解析标 invalid；归一覆盖 host 小写、去默认端口、query 排序、
 * 点段折叠；非 http(s) 标 unsupported 但返原串；统计支路与平均段数对账。
 */
class Urix2Test {

    /** 正常：完整 URL 五段拆解到位，路径段计数正确。 */
    @Test
    fun parseFullUrlSplitsAllParts() {
        val parts = UriParser.parse("http://example.com:8080/book/chapter?page=2")
        assertEquals(UriFlag.NORMAL, parts.flag)
        assertEquals("http", parts.scheme)
        assertEquals("example.com", parts.host)
        assertEquals(8080, parts.port)
        assertEquals("/book/chapter", parts.path)
        assertEquals("page=2", parts.query)
        assertEquals(listOf("book", "chapter"), parts.pathSegments)
    }

    /** 边界：缺 scheme 时补 http，标 assumed，原输入其余段照常拆解。 */
    @Test
    fun missingSchemeIsAssumedHttp() {
        val parts = UriParser.parse("example.com/book?q=1")
        assertEquals(UriFlag.ASSUMED_SCHEME, parts.flag)
        assertEquals("http", parts.scheme)
        assertEquals("example.com", parts.host)
        assertEquals("/book", parts.path)
    }

    /** 边界：端口低于 1 钳到 1，标 clamped；不整条判无效。 */
    @Test
    fun portBelowRangeIsClamped() {
        val parts = UriParser.parse("http://a.com:0")
        assertEquals(UriFlag.CLAMPED_PORT, parts.flag)
        assertEquals(1, parts.port)
    }

    /** 边界：端口高于 65535 钳到上限，标 clamped。 */
    @Test
    fun portAboveRangeIsClamped() {
        val parts = UriParser.parse("http://a.com:70000")
        assertEquals(UriFlag.CLAMPED_PORT, parts.flag)
        assertEquals(65535, parts.port)
    }

    /** 非法输入：null 与空白判 invalid，返回空基线各段。 */
    @Test
    fun blankInputIsInvalid() {
        assertTrue(UriParser.parse(null).flag == UriFlag.INVALID)
        assertTrue(UriParser.parse("   ").flag == UriFlag.INVALID)
        assertEquals(-1, UriParts.Empty.port)
    }

    /** 非法输入：端口不可解析判 invalid，不给近似端口。 */
    @Test
    fun nonNumericPortIsInvalid() {
        assertTrue(UriParser.parse("http://a.com:abc").flag == UriFlag.INVALID)
    }

    /** 非法输入：有 scheme 但主机缺失判 invalid。 */
    @Test
    fun missingHostIsInvalid() {
        assertTrue(UriParser.parse("http:///chapter").flag == UriFlag.INVALID)
    }

    /** 正常：userinfo 剥掉后主机段仍可采信。 */
    @Test
    fun userinfoIsStrippedFromAuthority() {
        val parts = UriParser.parse("http://user@a.com/x")
        assertEquals("a.com", parts.host)
        assertEquals(UriFlag.NORMAL, parts.flag)
    }

    /** 正常：归一后 host 小写、http 默认端口 80 省略。 */
    @Test
    fun normalizeLowercasesHostAndDropsDefaultPort() {
        val out = UrlNormalizer.normalize("HTTP://Example.COM:80/a")
        assertEquals(NormalizeFlag.NORMAL, out.flag)
        assertEquals("http://example.com/a", out.text)
    }

    /** 正常：查询参数按键再按值排序，同资源不同顺序归一为同一串。 */
    @Test
    fun normalizeSortsQueryPairs() {
        val out = UrlNormalizer.normalize("http://a.com/?z=1&a=2&a=1")
        assertEquals("http://a.com/?a=1&a=2&z=1", out.text)
    }

    /** 边界：点段折叠，`.` 丢弃、`..` 回退上一段，根上不越界。 */
    @Test
    fun normalizeFoldsDotSegments() {
        val out = UrlNormalizer.normalize("http://a.com/b/../c/./d")
        assertEquals("http://a.com/c/d", out.text)
    }

    /** 非法输入：非 http(s) 标 unsupported，原串原样返回不改写。 */
    @Test
    fun unsupportedSchemeReturnsOriginal() {
        val original = "ftp://a.com/pub/file"
        val out = UrlNormalizer.normalize(original)
        assertEquals(NormalizeFlag.UNSUPPORTED_SCHEME, out.flag)
        assertEquals(original, out.text)
    }

    /** 对账：四类支路计数与逐条登记一致，平均段数按解析次数摊算，Empty 归零。 */
    @Test
    fun statsRecorderMatchesBranches() {
        val recorder = UriStatsRecorder()
        recorder.recordParse(UriFlag.NORMAL, 3)
        recorder.recordParse(UriFlag.ASSUMED_SCHEME, 1)
        recorder.recordParse(UriFlag.CLAMPED_PORT, 2)
        recorder.recordParse(UriFlag.INVALID, 0)
        recorder.recordUnsupported()
        val stats = recorder.snapshot()
        assertEquals(4L, stats.parses)
        assertEquals(1L, stats.assumedScheme)
        assertEquals(1L, stats.clampedPort)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.unsupported)
        assertEquals(1.5, stats.averageSegments, 1e-9)
        assertFalse(UriStats.Empty === stats)
        assertEquals(0.0, UriStats.Empty.averageSegments, 1e-9)
    }
}
