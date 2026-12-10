package io.legado.app.core.charset.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GbkScorerTest {

    @Test
    fun `gbk valid pairs score high`() {
        // 首字节 0xC4 0xE5、次字节 0xE3 0xBA 落在 GBK 双字节区段
        val bytes = byteArrayOf(0xC4.toByte(), 0xE3.toByte(), 0xE5.toByte(), 0xBA.toByte())
        assertEquals(1f, GbkScorer.score(bytes), 0.0001f)
    }

    @Test
    fun `gbk invalid second byte scores lower`() {
        val bytes = byteArrayOf(0xC4.toByte(), 0x01, 0xE5.toByte(), 0x02)
        assertTrue(GbkScorer.score(bytes) < 1f)
        assertEquals(0f, GbkScorer.score(bytes), 0.0001f)
    }

    @Test
    fun `gbk pure ascii zero`() {
        assertEquals(0f, GbkScorer.score(byteArrayOf(0x41, 0x42, 0x43)), 0.0001f)
    }

    @Test
    fun `gbk empty zero`() {
        assertEquals(0f, GbkScorer.score(ByteArray(0)), 0.0001f)
    }

    @Test
    fun `utf16 le parity high`() {
        // LE：ASCII 字符高位零在奇数位
        val bytes = byteArrayOf(0x41, 0x00, 0x42, 0x00)
        assertEquals(1f, Utf16Scorer.score(bytes, true), 0.0001f)
    }

    @Test
    fun `utf16 be parity high`() {
        val bytes = byteArrayOf(0x00, 0x41, 0x00, 0x42)
        assertEquals(1f, Utf16Scorer.score(bytes, false), 0.0001f)
    }

    @Test
    fun `utf16 wrong parity low`() {
        val bytes = byteArrayOf(0x41, 0x00, 0x42, 0x00)
        assertEquals(0f, Utf16Scorer.score(bytes, false), 0.0001f)
    }

    @Test
    fun `utf16 empty zero`() {
        assertEquals(0f, Utf16Scorer.score(ByteArray(0), true), 0.0001f)
    }

    @Test
    fun `ascii full score`() {
        assertEquals(1f, AsciiScorer.score(byteArrayOf(0x41, 0x7F)), 0.0001f)
    }

    @Test
    fun `ascii mixed deducts`() {
        val bytes = byteArrayOf(0x41, 0x81.toByte(), 0x42, 0x82.toByte())
        assertEquals(0.5f, AsciiScorer.score(bytes), 0.0001f)
    }

    @Test
    fun `ascii empty zero`() {
        assertEquals(0f, AsciiScorer.score(ByteArray(0)), 0.0001f)
    }

    @Test
    fun `best picks highest`() {
        val table = ScoreTable(utf8 = 0.2f, gbk = 0.9f, utf16le = 0.1f, utf16be = 0.1f, ascii = 0.3f)
        assertEquals("gbk", table.best())
    }

    @Test
    fun `best tie priority utf8 first`() {
        val table = ScoreTable(0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
        assertEquals("utf8", table.best())
    }

    @Test
    fun `best tie priority gbk over ascii`() {
        val table = ScoreTable(0.1f, 0.6f, 0.2f, 0.2f, 0.6f)
        assertEquals("gbk", table.best())
    }

    @Test
    fun `best tie priority ascii over utf16le`() {
        val table = ScoreTable(0.1f, 0.1f, 0.5f, 0.2f, 0.5f)
        assertEquals("ascii", table.best())
    }

    @Test
    fun `best tie priority le over be`() {
        val table = ScoreTable(0.1f, 0.1f, 0.4f, 0.4f, 0.1f)
        assertEquals("utf16le", table.best())
    }
}
