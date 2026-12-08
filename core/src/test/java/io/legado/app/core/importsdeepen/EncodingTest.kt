package io.legado.app.core.importsdeepen

import io.legado.app.core.importsdeepen.encoding.EncodingCandidate
import io.legado.app.core.importsdeepen.encoding.EncodingKind
import io.legado.app.core.importsdeepen.encoding.EncodingNote
import io.legado.app.core.importsdeepen.encoding.EncodingSniffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EncodingSniffer] 编码嗅探单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：BOM 三路定死、UTF-8 严格校验、GB 双字节打分、UTF-16 零字节模式、
 * 空输入兜底、候选按置信度降序、证据不足出 UNKNOWN 且不抛异常。
 */
class EncodingTest {

    /** 由字节序列造头数组；比对按字节值，不依赖文件系统。 */
    private fun head(vararg bytes: Int): ByteArray = ByteArray(bytes.size) { bytes[it].toByte() }

    private fun hasKind(candidates: List<EncodingCandidate>, kind: EncodingKind) =
        candidates.any { it.kind == kind }

    /** null 输入：落空输入分支，不出首项，留 EMPTY_INPUT 痕。 */
    @Test
    fun nullHead_emptyBranch() {
        val r = EncodingSniffer.sniff(null)
        assertNull(r.primary)
        assertEquals(1, r.candidates.size)
        assertTrue(r.notes.contains(EncodingNote.EMPTY_INPUT))
    }

    /** 空数组：同 null 分支，不抛异常。 */
    @Test
    fun emptyHead_emptyBranch() {
        val r = EncodingSniffer.sniff(ByteArray(0))
        assertNull(r.primary)
        assertEquals(EncodingKind.UNKNOWN, r.candidates.first().kind)
    }

    /** UTF-8 BOM：EF BB BF 定死 UTF-8，置信度 1.0。 */
    @Test
    fun bomUtf8_primaryUtf8() {
        val r = EncodingSniffer.sniff(head(0xEF, 0xBB, 0xBF, 0x61))
        assertTrue(r.primary!!.kind == EncodingKind.UTF8)
        // BOM 原始置信度 1.0（EncodingSniffer:103），但样本 4 字节 < 32 走短样本封顶 0.50（:203-204）。
        val primary = requireNotNull(r.primary) { "UTF-8 BOM 用例应产出 primary 编码" }
        assertEquals(0.50, primary.confidence, 1e-9)
        assertTrue(r.notes.contains(EncodingNote.BOM_UTF8))
    }

    /** UTF-16 小端 BOM：FF FE。 */
    @Test
    fun bomUtf16Le_primaryLe() {
        val r = EncodingSniffer.sniff(head(0xFF, 0xFE, 0x00, 0x41))
        assertEquals(EncodingKind.UTF16LE, r.primary!!.kind)
        assertTrue(r.notes.contains(EncodingNote.BOM_UTF16_LE))
    }

    /** UTF-16 大端 BOM：FE FF。 */
    @Test
    fun bomUtf16Be_primaryBe() {
        val r = EncodingSniffer.sniff(head(0xFE, 0xFF, 0x41, 0x00))
        assertEquals(EncodingKind.UTF16BE, r.primary!!.kind)
        assertTrue(r.notes.contains(EncodingNote.BOM_UTF16_BE))
    }

    /** 纯 ASCII：严格 UTF-8 通过，出 UTF-8 候选。 */
    @Test
    fun ascii_validUtf8() {
        val r = EncodingSniffer.sniff(head(0x61, 0x62, 0x63, 0x31))
        assertTrue(hasKind(r.candidates, EncodingKind.UTF8))
        assertTrue(r.notes.contains(EncodingNote.STRICT_UTF8))
    }

    /** 中文 UTF-8 字节：严格校验通过，出 UTF-8 候选。 */
    @Test
    fun chineseBytes_validUtf8() {
        val bytes = "你好".encodeToByteArray()
        val r = EncodingSniffer.sniff(bytes)
        assertTrue(hasKind(r.candidates, EncodingKind.UTF8))
    }

    /** GB18030 双字节命中：出 GB 候选并留打分痕。 */
    @Test
    fun gbDoubleByte_gbCandidate() {
        val r = EncodingSniffer.sniff(head(0xC4, 0xE3, 0xC4, 0xE3, 0xC4, 0xE3))
        assertTrue(hasKind(r.candidates, EncodingKind.GB18030))
        assertTrue(r.notes.contains(EncodingNote.GB_DOUBLE_BYTE))
    }

    /** 候选列表按置信度降序排列（稳定序）。 */
    @Test
    fun candidates_sortedDesc() {
        val r = EncodingSniffer.sniff(head(0xC4, 0xE3, 0xC4, 0xE3, 0xC4, 0xE3))
        for (i in 0 until r.candidates.size - 1) {
            assertTrue(r.candidates[i].confidence >= r.candidates[i + 1].confidence)
        }
    }

    /** 过长编码 0xC0 起头：非法 UTF-8，不出 UTF-8 候选。 */
    @Test
    fun illegalLead_noUtf8() {
        val r = EncodingSniffer.sniff(head(0xC0, 0xC1))
        assertTrue(!hasKind(r.candidates, EncodingKind.UTF8))
    }

    /** 末尾停在多字节中间：截断样本不判合法 UTF-8。 */
    @Test
    fun truncatedMultibyte_noUtf8() {
        val r = EncodingSniffer.sniff(head(0xE4))
        assertTrue(!hasKind(r.candidates, EncodingKind.UTF8))
    }

    /** 各路证据都弱：出 UNKNOWN 低置信度候选，首项置空交人工复核。 */
    @Test
    fun weakInput_unknownCandidate() {
        val r = EncodingSniffer.sniff(head(0x80))
        assertTrue(hasKind(r.candidates, EncodingKind.UNKNOWN))
        assertNull(r.primary)
    }

    /** 无 BOM UTF-16：零字节偏落奇位，出小端候选。 */
    @Test
    fun utf16ZeroByte_leCandidate() {
        val r = EncodingSniffer.sniff(head(0x80, 0x00, 0x80, 0x00))
        assertTrue(hasKind(r.candidates, EncodingKind.UTF16LE))
        assertTrue(r.notes.contains(EncodingNote.UTF16_ZERO_BYTE))
    }

    /** 短样本：留 SHORT_SAMPLE 痕，置信度封顶。 */
    @Test
    fun shortSample_noteAndCap() {
        val r = EncodingSniffer.sniff(head(0x61, 0x62))
        assertTrue(r.notes.contains(EncodingNote.SHORT_SAMPLE))
        assertTrue(r.candidates.all { it.confidence <= 0.50 })
    }
}
