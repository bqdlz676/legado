package io.legado.app.core.imports

import io.legado.app.core.imports.sniff.FormatKind
import io.legado.app.core.imports.sniff.SniffNote
import io.legado.app.core.imports.sniff.SniffResult
import io.legado.app.core.imports.sniff.FormatSniffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FormatSniffer] 格式嗅探单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：扩展名/魔数双路命中、一致印证、冲突魔数优先、缺路兜底、
 * 两路皆不中给 UNKNOWN 并留原因；短头空头不抛异常。
 */
class SniffTest {

    /** 由字节序列造头数组；魔数比对按字节值，不依赖文件系统。 */
    private fun head(vararg bytes: Int): ByteArray = ByteArray(bytes.size) { bytes[it].toByte() }

    /** 造 PalmDOC 族 MOBI 头：偏移 60 起 "MOBI"。 */
    private fun mobiHead(): ByteArray {
        val h = ByteArray(64)
        h[60] = 0x4D // M
        h[61] = 0x4F // O
        h[62] = 0x42 // B
        h[63] = 0x49 // I
        return h
    }

    /** PDF 扩展名命中：仅扩展名一路，byMagic 为 false。 */
    @Test
    fun pdf_extensionKnown() {
        val r = FormatSniffer.sniff("pdf", null)
        assertTrue(r is SniffResult.Known)
        val k = r as SniffResult.Known
        assertEquals(FormatKind.PDF, k.kind)
        assertTrue(k.byExtension)
        assertFalse(k.byMagic)
    }

    /** PDF 魔数命中：`%PDF-` 头字节指向 PDF。 */
    @Test
    fun pdf_magicKnown() {
        val r = FormatSniffer.sniff(null, head(0x25, 0x50, 0x44, 0x46, 0x2D))
        assertTrue(r is SniffResult.Known)
        val k = r as SniffResult.Known
        assertEquals(FormatKind.PDF, k.kind)
        assertTrue(k.byMagic)
    }

    /** EPUB 扩展名命中。 */
    @Test
    fun epub_extensionKnown() {
        val r = FormatSniffer.sniff(".epub", ByteArray(0))
        assertTrue(r is SniffResult.Known)
        assertEquals(FormatKind.EPUB, (r as SniffResult.Known).kind)
    }

    /** MOBI 魔数命中：偏移 60 的 MOBI 标识。 */
    @Test
    fun mobi_magicKnown() {
        val r = FormatSniffer.sniff(null, mobiHead())
        assertTrue(r is SniffResult.Known)
        val k = r as SniffResult.Known
        assertEquals(FormatKind.MOBI, k.kind)
        assertTrue(k.byMagic)
    }

    /** AZW3 扩展名命中（azw 别名同口径）。 */
    @Test
    fun azw3_extensionKnown() {
        val r = FormatSniffer.sniff("azw3", null)
        assertTrue(r is SniffResult.Known)
        assertEquals(FormatKind.AZW3, (r as SniffResult.Known).kind)
    }

    /** TXT 扩展名命中。 */
    @Test
    fun txt_extensionKnown() {
        val r = FormatSniffer.sniff("TXT", null)
        assertTrue(r is SniffResult.Known)
        assertEquals(FormatKind.TXT, (r as SniffResult.Known).kind)
    }

    /** 扩展名与魔数都对不上：落 UNKNOWN 且原因非空。 */
    @Test
    fun unknown_bothMiss() {
        val r = FormatSniffer.sniff("xyz", head(0x00, 0x01, 0x02, 0x03))
        assertTrue(r is SniffResult.Unknown)
        assertTrue((r as SniffResult.Unknown).reasons.isNotEmpty())
    }

    /** 扩展名与头字节双缺：UNKNOWN 至少留两条原因。 */
    @Test
    fun unknown_bothMissing() {
        val r = FormatSniffer.sniff(null, null)
        assertTrue(r is SniffResult.Unknown)
        val u = r as SniffResult.Unknown
        assertTrue(u.reasons.size >= 2)
        assertTrue(u.notes.contains(SniffNote.NoExtension))
        assertTrue(u.notes.contains(SniffNote.NoHeadBytes))
    }

    /** 扩展名与魔数冲突：魔数优先，留冲突痕。 */
    @Test
    fun conflict_magicWins() {
        val r = FormatSniffer.sniff("mobi", head(0x25, 0x50, 0x44, 0x46, 0x2D))
        assertTrue(r is SniffResult.Known)
        val k = r as SniffResult.Known
        assertEquals(FormatKind.PDF, k.kind)
        assertTrue(k.byMagic)
        assertTrue(k.notes.contains(SniffNote.ExtMagicConflict))
    }

    /** 仅扩展名命中、无头字节：依扩展名给结论，byMagic 为 false。 */
    @Test
    fun mobi_extensionOnly() {
        val r = FormatSniffer.sniff("mobi", null)
        assertTrue(r is SniffResult.Known)
        val k = r as SniffResult.Known
        assertEquals(FormatKind.MOBI, k.kind)
        assertFalse(k.byMagic)
    }

    /** ZIP 魔数（PK\x03\x04）无扩展名：按内容判 EPUB。 */
    @Test
    fun epub_magicOnly() {
        val r = FormatSniffer.sniff(null, head(0x50, 0x4B, 0x03, 0x04))
        assertTrue(r is SniffResult.Known)
        assertEquals(FormatKind.EPUB, (r as SniffResult.Known).kind)
    }

    /** 扩展名 + 魔数一致：两路印证，留 Consistent 痕。 */
    @Test
    fun consistent_bothAgree() {
        val r = FormatSniffer.sniff("epub", head(0x50, 0x4B, 0x03, 0x04))
        assertTrue(r is SniffResult.Known)
        val k = r as SniffResult.Known
        assertEquals(FormatKind.EPUB, k.kind)
        assertTrue(k.notes.contains(SniffNote.ExtMagicConsistent))
    }

    /** 空头数组不崩溃：退化为仅扩展名判定。 */
    @Test
    fun emptyHead_noCrash() {
        val r = FormatSniffer.sniff("txt", ByteArray(0))
        assertTrue(r is SniffResult.Known)
        assertEquals(FormatKind.TXT, (r as SniffResult.Known).kind)
    }
}
