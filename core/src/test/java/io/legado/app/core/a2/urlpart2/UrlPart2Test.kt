package io.legado.app.core.a2.urlpart2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * urlpart2 四件（Model / UrlEncode2 / UrlPartKernel2 / UrlPart2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：scheme / host / port / path / query / fragment 切分；
 * 默认端口省略；百分号编码还原与规范再编码；三态分桶与统计快照对账。
 */
class UrlPart2Test {

    /** 正例：http 地址各部件落位，无显式端口按省略态。 */
    @Test
    fun plainHttp() {
        val out = UrlPartKernel2.parse("http://example.com/path?q=1")
        assertEquals("http", out.scheme)
        assertEquals("example.com", out.host)
        assertNull(out.port)
        assertEquals("/path", out.path)
        assertEquals("q=1", out.query)
        assertEquals(UrlPart2Mark2.PLAIN, out.mark)
    }

    /** 正例：https 无显式端口，默认端口省略态成立。 */
    @Test
    fun httpsDefaultPortOmitted() {
        val out = UrlPartKernel2.parse("https://example.com/")
        assertEquals("https", out.scheme)
        assertNull(out.port)
        assertTrue(out.portOmitted)
    }

    /** 正例：非默认端口 8080 显式保留，省略态不成立。 */
    @Test
    fun explicitNonDefaultPort() {
        val out = UrlPartKernel2.parse("http://example.com:8080/a")
        assertEquals(8080, out.port)
        assertFalse(out.portOmitted)
    }

    /** 正例：显式给出 http 默认端口 80，仍记省略态。 */
    @Test
    fun explicitDefaultPort() {
        val out = UrlPartKernel2.parse("http://example.com:80/")
        assertEquals(80, out.port)
        assertTrue(out.portOmitted)
    }

    /** 边界：scheme 与主机名归一为小写。 */
    @Test
    fun schemeHostLowercase() {
        val out = UrlPartKernel2.parse("HTTP://Example.COM/p")
        assertEquals("http", out.scheme)
        assertEquals("example.com", out.host)
    }

    /** 正例：fragment 与 path 切分，query 为空。 */
    @Test
    fun fragmentSplit() {
        val out = UrlPartKernel2.parse("http://example.com/p#frag")
        assertEquals("/p", out.path)
        assertEquals("frag", out.fragment)
        assertNull(out.query)
    }

    /** 正例：多参数 query 整体保留。 */
    @Test
    fun queryMultiple() {
        val out = UrlPartKernel2.parse("http://example.com/p?a=1&b=2")
        assertEquals("a=1&b=2", out.query)
    }

    /** 边界：路径空格百分号编码还原为空格，再编码回 %20。 */
    @Test
    fun percentDecodeSpace() {
        val out = UrlPartKernel2.parse("http://example.com/a%20b")
        assertEquals("/a b", out.decodedPath)
        assertEquals("/a%20b", out.reencoded)
    }

    /** 边界：两位十六进制大写编码还原为 A。 */
    @Test
    fun percentDecodeHexUpper() {
        val out = UrlPartKernel2.parse("http://example.com/x%41y")
        assertEquals("/xAy", out.decodedPath)
        assertEquals("/xAy", out.reencoded)
    }

    /** 正例：userinfo 段剥离，主机落位。 */
    @Test
    fun userinfoStripped() {
        val out = UrlPartKernel2.parse("http://user@example.com/")
        assertEquals("example.com", out.host)
    }

    /** 边界：根路径为空串。 */
    @Test
    fun rootPathEmpty() {
        val out = UrlPartKernel2.parse("http://example.com")
        assertEquals("", out.path)
        assertNull(out.query)
    }

    /** 推定：首尾空白剥离后成功，记 ASSUMED。 */
    @Test
    fun trimmedAssumed() {
        val out = UrlPartKernel2.parse(" http://example.com/ ")
        assertEquals("http", out.scheme)
        assertEquals(UrlPart2Mark2.ASSUMED, out.mark)
    }

    /** 钳制：端口 99999 越出 65535，收口到上界，记 CLAMPED。 */
    @Test
    fun clampedPortOverflow() {
        val out = UrlPartKernel2.parse("http://example.com:99999/a")
        assertEquals(65535, out.port)
        assertEquals(UrlPart2Mark2.CLAMPED, out.mark)
    }

    /** 非法：无 scheme 分隔、端口非数字均判 INVALID。 */
    @Test
    fun invalidNoSchemeAndBadPort() {
        val noScheme = UrlPartKernel2.parse("example.com/path")
        assertEquals(UrlPart2Mark2.INVALID, noScheme.mark)
        assertNull(noScheme.scheme)

        val badPort = UrlPartKernel2.parse("http://example.com:ab/")
        assertEquals(UrlPart2Mark2.INVALID, badPort.mark)
        assertNull(badPort.port)
    }

    /** 统计：累加器对账轮次 4 / 有效 3 / 默认端口 1 / query 1 / 非法 1；Empty 全零。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = UrlPart2Stats2Recorder()
        recorder.record(UrlPartKernel2.parse("http://example.com/path?q=1"))
        recorder.record(UrlPartKernel2.parse("http://example.com:80/"))
        recorder.record(UrlPartKernel2.parse("http://example.com/p?a=1&b=2"))
        recorder.record(UrlPartKernel2.parse("example.com/path"))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(3, stats.parsedCount)
        assertEquals(1, stats.defaultPortCount)
        assertEquals(2, stats.queryCount)
        assertEquals(3, stats.decodedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, UrlPart2Stats2.Empty.assumedCount)
    }
}
