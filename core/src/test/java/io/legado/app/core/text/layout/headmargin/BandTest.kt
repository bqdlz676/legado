package io.legado.app.core.text.layout.headmargin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书眉带单测：未知方位回落页脚、坏占高回落一行高、空文字留痕。纯 JVM 夹具，不读资产、不联网。
 */
class BandTest {

    // ① 未知方位串：判 invalid 归 FOOT 标 assumed；HEAD 忽略大小写认页眉。
    @Test
    fun `unknown side judges invalid and falls back to foot with assumed`() {
        val unknown = Band.of("SIDEBAR", 30f, "书名", lineHeightPx = 20f)
        assertTrue(unknown.invalid)
        assertTrue(unknown.assumed)
        assertEquals(HeadSide.FOOT, unknown.side)

        val head = Band.of("head", 30f, "书名", lineHeightPx = 20f)
        assertFalse(head.invalid)
        assertFalse(head.assumed)
        assertEquals(HeadSide.HEAD, head.side)
    }

    // ② heightPx ≤0：判 invalid 回落一行高标 assumed；行高基准自身坏时退回默认 24。
    @Test
    fun `nonpositive height falls back to one line with assumed`() {
        val zero = Band.of("FOOT", 0f, "卷名", lineHeightPx = 20f)
        assertTrue(zero.invalid)
        assertTrue(zero.assumed)
        assertEquals(20f, zero.heightPx, 1e-6f)

        val negative = Band.of("FOOT", -4f, "卷名", lineHeightPx = 20f)
        assertTrue(negative.invalid)
        assertEquals(20f, negative.heightPx, 1e-6f)

        val badLine = Band.of("FOOT", -4f, "卷名", lineHeightPx = 0f)
        assertTrue(badLine.assumed)
        assertEquals(Band.DEFAULT_LINE_HEIGHT_PX, badLine.heightPx, 1e-6f)
    }

    // ③ 空 text：标 blank，原文保留；空白串不被清空改写。
    @Test
    fun `blank text flagged blank and retained`() {
        val blank = Band.of("HEAD", 30f, "   ", lineHeightPx = 20f)
        assertTrue(blank.blank)
        assertEquals("   ", blank.text)
        assertFalse(blank.invalid)

        val empty = Band.of("HEAD", 30f, "", lineHeightPx = 20f)
        assertTrue(empty.blank)
        assertEquals("", empty.text)
    }

    // 合法规格原样生效，不标 invalid / assumed / blank。
    @Test
    fun `valid band passes through`() {
        val band = Band.of("HEAD", 30f, "红楼梦", lineHeightPx = 20f)
        assertFalse(band.invalid)
        assertFalse(band.assumed)
        assertFalse(band.blank)
        assertEquals(HeadSide.HEAD, band.side)
        assertEquals(30f, band.heightPx, 1e-6f)
        assertEquals("红楼梦", band.text)
    }
}
