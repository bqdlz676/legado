package io.legado.app.core.a2.checksum2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * checksum2 四件（Crc322 / Adler322 / SumCheck2 / DiffLocate2 + Checksum2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：CRC32 反射多项式 0xEDB88320 查表，固定向量对齐 zlib 同口径；
 * Adler-32 模 65521，固定向量对齐 zlib 同口径；累加三口径固定回算值；
 * 差异定位等长逐字节给相异下标，长度不一致标 INVALID；空输入标 ASSUMED。
 */
class Checksum2Test {

    private fun bytes(s: String): ByteArray = s.toByteArray(Charsets.UTF_8)

    // —— 正例：CRC32 ——

    /** 推定：空字节串 CRC32 回执 0，标 ASSUMED。 */
    @Test
    fun crcEmptyAssumed() {
        val recorder = Checksum2Stats2Recorder()
        val r = Crc322.compute(ByteArray(0))
        recorder.recordCrc(r.mark)
        assertEquals(ChecksumMark2.ASSUMED, r.mark)
        assertEquals(0L, r.value)
        assertEquals(1, recorder.snapshot().assumedCount)
    }

    /** 正例：CRC32("a") = 0xE8B7BE43。 */
    @Test
    fun crcOfA() {
        val recorder = Checksum2Stats2Recorder()
        val r = Crc322.compute(bytes("a"))
        recorder.recordCrc(r.mark)
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0xE8B7BE43L, r.value)
        assertEquals(1, recorder.snapshot().crcOps)
    }

    /** 正例：CRC32("abc") = 0x352441C2。 */
    @Test
    fun crcOfAbc() {
        val r = Crc322.compute(bytes("abc"))
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0x352441C2L, r.value)
    }

    /** 正例：CRC32("123456789") = 0xCBF43926（标准校验向量）。 */
    @Test
    fun crcOfNumericNine() {
        val r = Crc322.compute(bytes("123456789"))
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0xCBF43926L, r.value)
    }

    /** 正例：CRC32("foobar") = 0x9EF61F95。 */
    @Test
    fun crcOfFoobar() {
        val r = Crc322.compute(bytes("foobar"))
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0x9EF61F95L, r.value)
    }

    // —— 正例：Adler-32 ——

    /** 推定：空字节串 Adler-32 回执基线 1，标 ASSUMED。 */
    @Test
    fun adlerEmptyAssumed() {
        val r = Adler322.compute(ByteArray(0))
        assertEquals(ChecksumMark2.ASSUMED, r.mark)
        assertEquals(1L, r.value)
    }

    /** 正例：Adler-32("a") = 0x00620062。 */
    @Test
    fun adlerOfA() {
        val recorder = Checksum2Stats2Recorder()
        val r = Adler322.compute(bytes("a"))
        recorder.recordAdler(r.mark)
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0x00620062L, r.value)
        assertEquals(1, recorder.snapshot().adlerOps)
    }

    /** 正例：Adler-32("abc") = 0x024D0127。 */
    @Test
    fun adlerOfAbc() {
        val r = Adler322.compute(bytes("abc"))
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0x024D0127L, r.value)
    }

    /** 正例：Adler-32("123456789") = 0x091E01DE（标准校验向量）。 */
    @Test
    fun adlerOfNumericNine() {
        val r = Adler322.compute(bytes("123456789"))
        assertEquals(ChecksumMark2.PLAIN, r.mark)
        assertEquals(0x091E01DEL, r.value)
    }

    // —— 正例：累加 / 异或 ——

    /** 正例："abc" sum8=38、sum16=294、xor8=96。 */
    @Test
    fun sumAbc() {
        val recorder = Checksum2Stats2Recorder()
        val s8 = SumCheck2.sum8(bytes("abc"))
        val s16 = SumCheck2.sum16(bytes("abc"))
        val x = SumCheck2.xor8(bytes("abc"))
        recorder.recordSum(s8.mark)
        assertEquals(ChecksumMark2.PLAIN, s8.mark)
        assertEquals(38, s8.value)
        assertEquals(294, s16.value)
        assertEquals(96, x.value)
        assertEquals(1, recorder.snapshot().sumOps)
    }

    /** 正例："123456789" sum8=221、sum16=477、xor8=49。 */
    @Test
    fun sumNumericNine() {
        val s8 = SumCheck2.sum8(bytes("123456789"))
        val s16 = SumCheck2.sum16(bytes("123456789"))
        val x = SumCheck2.xor8(bytes("123456789"))
        assertEquals(221, s8.value)
        assertEquals(477, s16.value)
        assertEquals(49, x.value)
    }

    /** 推定：空字节串三口径均回执 0，标 ASSUMED；空记录器快照即 Empty 基线。 */
    @Test
    fun sumEmptyAssumed() {
        assertEquals(0, SumCheck2.sum8(ByteArray(0)).value)
        assertEquals(0, SumCheck2.sum16(ByteArray(0)).value)
        assertEquals(0, SumCheck2.xor8(ByteArray(0)).value)
        assertEquals(ChecksumMark2.ASSUMED, SumCheck2.sum8(ByteArray(0)).mark)
        assertEquals(Checksum2Stats2.Empty, Checksum2Stats2Recorder().snapshot())
    }

    // —— 差异定位 ——

    /** 正例：两段等长且全同，相异下标表为空，PLAIN。 */
    @Test
    fun diffEqualBytes() {
        val recorder = Checksum2Stats2Recorder()
        val report = DiffLocate2.locate(bytes("abc"), bytes("abc"))
        recorder.recordDiff(report.mark)
        assertEquals(ChecksumMark2.PLAIN, report.mark)
        assertEquals(emptyList<Int>(), report.differing)
        assertEquals(1, recorder.snapshot().diffOps)
    }

    /** 正例："abc" 与 "axc" 仅下标 1 相异，回执 [1]。 */
    @Test
    fun diffSingleIndex() {
        val report = DiffLocate2.locate(bytes("abc"), bytes("axc"))
        assertEquals(ChecksumMark2.PLAIN, report.mark)
        assertEquals(listOf(1), report.differing)
    }

    /** 非法：两段长度不一致，不可按位比对，回执空表并标 INVALID。 */
    @Test
    fun diffLengthMismatchInvalid() {
        val recorder = Checksum2Stats2Recorder()
        val report = DiffLocate2.locate(bytes("ab"), bytes("abc"))
        recorder.recordDiff(report.mark)
        assertEquals(ChecksumMark2.INVALID, report.mark)
        assertEquals(emptyList<Int>(), report.differing)
        assertEquals(1, recorder.snapshot().invalidCount)
    }
}
