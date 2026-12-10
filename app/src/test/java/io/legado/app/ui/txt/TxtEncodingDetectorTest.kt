package io.legado.app.ui.txt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [TxtEncodingDetector] 纯函数单测：逐 sealed 分支与六类边界推演 BOM 优先、UTF-16 与
 * GB18030 区分、并列确定序、短前缀兜底、非法 UTF-8 兜底与正文偏移。纯 JVM，不引平台 /
 * 视图类型；断言都打到编码名、偏移、依据码与拒绝原因码，可失败。
 */
class TxtEncodingDetectorTest {

    private fun detect(vararg values: Int): TxtEncodingState =
        TxtEncodingDetector.detect(ByteArray(values.size) { values[it].toByte() })

    private fun resolved(state: TxtEncodingState): TxtEncodingState.TxtEncodingResolved =
        state as TxtEncodingState.TxtEncodingResolved

    private fun fallback(state: TxtEncodingState): TxtEncodingState.TxtEncodingFallback =
        state as TxtEncodingState.TxtEncodingFallback

    private fun rejected(state: TxtEncodingState): TxtEncodingState.TxtEncodingRejected =
        state as TxtEncodingState.TxtEncodingRejected

    @Test
    fun `empty prefix rejects empty input with zero offset and no evidence`() {
        val state = detect()

        val rejected = rejected(state)
        assertEquals(TxtEncodingRejectReason.EMPTY_INPUT, rejected.reason)
        assertEquals(0, rejected.bodyOffset)
        assertNull(rejected.evidence)
    }

    @Test
    fun `utf8 bom resolves utf8 with body offset three`() {
        val state = detect(0xEF, 0xBB, 0xBF, 0x61, 0x62, 0x63)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF8, resolved.charset)
        assertEquals(3, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.BOM_UTF8, resolved.evidence)
    }

    @Test
    fun `utf16 little endian bom resolves little endian with body offset two`() {
        val state = detect(0xFF, 0xFE, 0x65, 0x00, 0x66, 0x00)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF16_LE, resolved.charset)
        assertEquals(2, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.BOM_UTF16_LE, resolved.evidence)
    }

    @Test
    fun `utf16 big endian bom resolves big endian with body offset two`() {
        val state = detect(0xFE, 0xFF, 0x00, 0x65, 0x00, 0x66)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF16_BE, resolved.charset)
        assertEquals(2, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.BOM_UTF16_BE, resolved.evidence)
    }

    @Test
    fun `utf8 bom without body rejects bom only at offset three`() {
        val state = detect(0xEF, 0xBB, 0xBF)

        val rejected = rejected(state)
        assertEquals(TxtEncodingRejectReason.BOM_ONLY, rejected.reason)
        assertEquals(3, rejected.bodyOffset)
        assertEquals(TxtEncodingEvidence.BOM_UTF8, rejected.evidence)
    }

    @Test
    fun `utf16 bom without body rejects bom only at offset two`() {
        val state = detect(0xFF, 0xFE)

        val rejected = rejected(state)
        assertEquals(TxtEncodingRejectReason.BOM_ONLY, rejected.reason)
        assertEquals(2, rejected.bodyOffset)
        assertEquals(TxtEncodingEvidence.BOM_UTF16_LE, rejected.evidence)
    }

    @Test
    fun `utf8 bom followed by invalid body rejects contradiction`() {
        val state = detect(0xEF, 0xBB, 0xBF, 0x81, 0x40)

        val rejected = rejected(state)
        assertEquals(TxtEncodingRejectReason.BOM_CONTRADICTION, rejected.reason)
        assertEquals(3, rejected.bodyOffset)
        assertEquals(TxtEncodingEvidence.BOM_UTF8, rejected.evidence)
    }

    @Test
    fun `plain ascii without bom resolves strict utf8 at offset zero`() {
        val state = detect(0x72, 0x65, 0x61, 0x64)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF8, resolved.charset)
        assertEquals(0, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.STRICT_UTF8, resolved.evidence)
    }

    @Test
    fun `valid two byte utf8 sequence resolves utf8`() {
        val state = detect(0xE4, 0xB8, 0xAD)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF8, resolved.charset)
        assertEquals(0, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.STRICT_UTF8, resolved.evidence)
    }

    @Test
    fun `gb18030 double byte pairs resolve gb18030`() {
        val state = detect(0xD6, 0x41, 0xCE, 0x41)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_GB18030, resolved.charset)
        assertEquals(0, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.GB18030_RANGE_HIT, resolved.evidence)
    }

    @Test
    fun `gb18030 four byte sequence resolves gb18030`() {
        val state = detect(0x81, 0x30, 0x81, 0x30)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_GB18030, resolved.charset)
        assertEquals(TxtEncodingEvidence.GB18030_RANGE_HIT, resolved.evidence)
    }

    @Test
    fun `utf16 little endian zero pattern resolves little endian without bom`() {
        val state = detect(0x80, 0x00, 0x80, 0x00, 0x80, 0x00, 0x80, 0x00)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF16_LE, resolved.charset)
        assertEquals(0, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.UTF16_ZERO_PATTERN, resolved.evidence)
    }

    @Test
    fun `utf16 big endian zero pattern resolves big endian without bom`() {
        val state = detect(0x00, 0x80, 0x00, 0x80, 0x00, 0x80, 0x00, 0x80)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF16_BE, resolved.charset)
        assertEquals(0, resolved.bodyOffset)
        assertEquals(TxtEncodingEvidence.UTF16_ZERO_PATTERN, resolved.evidence)
    }

    @Test
    fun `gb18030 and utf16 pattern tie picks gb18030 by fixed order`() {
        val state = detect(
            0xD6, 0x41, 0xCE, 0x41,
            0x41, 0x00, 0x42, 0x00,
            0x43, 0x00, 0x44, 0x00,
        )

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_GB18030, resolved.charset)
        assertEquals(TxtEncodingEvidence.GB18030_RANGE_HIT, resolved.evidence)
    }

    @Test
    fun `single ascii byte short prefix falls back utf8`() {
        val state = detect(0x65)

        val fallback = fallback(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF8, fallback.charset)
        assertEquals(0, fallback.bodyOffset)
        assertEquals(TxtEncodingEvidence.FALLBACK_UTF8, fallback.evidence)
    }

    @Test
    fun `two non ascii bytes short prefix rejects`() {
        val state = detect(0x81, 0x40)

        val rejected = rejected(state)
        assertEquals(TxtEncodingRejectReason.SHORT_PREFIX, rejected.reason)
        assertEquals(0, rejected.bodyOffset)
        assertNull(rejected.evidence)
    }

    @Test
    fun `invalid utf8 without alternative falls back gb18030`() {
        val state = detect(0xF5, 0x20, 0xF5, 0x20)

        val fallback = fallback(state)
        assertEquals(TxtEncodingLimits.CHARSET_GB18030, fallback.charset)
        assertEquals(0, fallback.bodyOffset)
        assertEquals(TxtEncodingEvidence.FALLBACK_GB18030, fallback.evidence)
    }

    @Test
    fun `truncated multibyte tail still resolves utf8`() {
        val state = detect(0xE4, 0xB8)

        val resolved = resolved(state)
        assertEquals(TxtEncodingLimits.CHARSET_UTF8, resolved.charset)
        assertEquals(TxtEncodingEvidence.STRICT_UTF8, resolved.evidence)
    }

    @Test
    fun `same prefix twice returns equal verdict`() {
        val first = detect(0xD6, 0x41, 0xCE, 0x41)
        val second = detect(0xD6, 0x41, 0xCE, 0x41)

        val firstResolved = resolved(first)
        val secondResolved = resolved(second)
        assertEquals(firstResolved.charset, secondResolved.charset)
        assertEquals(firstResolved.bodyOffset, secondResolved.bodyOffset)
        assertEquals(firstResolved.evidence, secondResolved.evidence)
    }

    @Test
    fun `rejected short prefix carries reason and empty evidence slot`() {
        val state = detect(0x80)

        val rejected = rejected(state)
        assertEquals(TxtEncodingRejectReason.SHORT_PREFIX, rejected.reason)
        assertNull(rejected.evidence)
        assertEquals(0, rejected.bodyOffset)
    }
}
