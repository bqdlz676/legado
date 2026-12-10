package io.legado.app.core.charset.decide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CharsetDeciderTest {

    @Test
    fun `bom beats scores`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41, 0x00)
        val report = CharsetDecider.decide(bytes, 1700000000000L)
        assertEquals("UTF-16LE", report.charset)
        assertEquals(1f, report.confidence, 0.0001f)
        assertTrue(report.reason.contains("bom"))
    }

    @Test
    fun `decide gbk score path`() {
        val bytes = byteArrayOf(0xC4.toByte(), 0xE3.toByte(), 0xE5.toByte(), 0xBA.toByte())
        val report = CharsetDecider.decide(bytes, 1700000000000L)
        assertEquals("GBK", report.charset)
        assertTrue(report.confidence >= 0.35f)
        assertTrue(report.reason.contains("score"))
    }

    @Test
    fun `low confidence falls back utf8`() {
        // 高位落单 + 少量 ASCII：各打分项均低于 0.35，触发兜底
        val bytes = byteArrayOf(0xFF.toByte(), 0x01, 0x81.toByte())
        val report = CharsetDecider.decide(bytes, 1700000000000L)
        assertEquals("UTF-8", report.charset)
        assertTrue(report.reason.contains("low-confidence"))
    }

    @Test
    fun `empty bytes fallback empty reason`() {
        val report = DecodeFallback.forBytes(ByteArray(0), CharsetDecider.decide(ByteArray(0), 1L))
        assertEquals("UTF-8", report.charset)
        assertEquals("empty", report.reason)
    }

    @Test
    fun `non empty fallback returns decider`() {
        val bytes = byteArrayOf(0x41, 0x42)
        val decider = CharsetDecider.decide(bytes, 1L)
        assertSame(decider, DecodeFallback.forBytes(bytes, decider))
    }

    @Test
    fun `render two decimals`() {
        val report = DecideReport("UTF-8", 0.92f, "score")
        assertEquals("UTF-8 (0.92) score", DecideRender.describe(report))
    }

    @Test
    fun `render rounds two decimals`() {
        val report = DecideReport("GBK", 0.925f, "score")
        assertEquals("GBK (0.93) score", DecideRender.describe(report))
    }

    @Test
    fun `render keeps low confidence reason`() {
        val report = DecideReport("UTF-8", 0.2f, "low-confidence")
        val text = DecideRender.describe(report)
        assertTrue(text.contains("low-confidence"))
        assertTrue(text.startsWith("UTF-8 (0.20)"))
    }

    @Test
    fun `render zero confidence`() {
        val report = DecideReport("UTF-8", 0f, "empty")
        assertEquals("UTF-8 (0.00) empty", DecideRender.describe(report))
    }

    @Test
    fun `decide empty goes low confidence before fallback`() {
        val report = CharsetDecider.decide(ByteArray(0), 42L)
        assertEquals("UTF-8", report.charset)
        assertTrue(report.reason.contains("low-confidence"))
    }

    @Test
    fun `decide nowMs stamped in reason`() {
        val bytes = byteArrayOf(0x41, 0x42, 0x43)
        val report = CharsetDecider.decide(bytes, 1700000000123L)
        assertTrue(report.reason.contains("1700000000123"))
    }

    @Test
    fun `bom report confidence full`() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val report = CharsetDecider.decide(bytes, 7L)
        assertEquals("UTF-8", report.charset)
        assertEquals(1f, report.confidence, 0.0001f)
    }
}
