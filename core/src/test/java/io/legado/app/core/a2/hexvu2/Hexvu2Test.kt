package io.legado.app.core.a2.hexvu2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hexvu2 四件（HexModel2 / HexRules2 / HexCore2 / Hexvu2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：分组形态 `00 1F A3` 与连续形态 `001FA3` 双出；
 * 大小写不敏感解码；奇数数码高位补零记推定；非法字符留下标；分组宽度越界夹取；
 * 转储解码逐字节可逆；统计对账。
 */
class Hexvu2Test {

    /** 正例：单字节转储两位十六进制，分组与连续形态一致。 */
    @Test
    fun dumpSingleBytePair() {
        val out = HexCore2.dump(byteArrayOf(0x1F))
        assertEquals(listOf(31), out.bytes)
        assertEquals("1F", out.grouped)
        assertEquals("1F", out.compact)
        assertEquals(1, out.groupWidth)
        assertEquals(HexMark2.PLAIN, out.mark)
    }

    /** 正例：三字节分组形态按字节切组，连续形态无分隔。 */
    @Test
    fun dumpThreeBytesGrouped() {
        val out = HexCore2.dump(byteArrayOf(0x00, 0x1F, 0xA3.toByte()))
        assertEquals(listOf(0, 31, 163), out.bytes)
        assertEquals("00 1F A3", out.grouped)
        assertEquals("001FA3", out.compact)
        assertEquals(HexMark2.PLAIN, out.mark)
    }

    /** 边界：零字节与满字节前导零保留，不缩成单数码。 */
    @Test
    fun dumpLeadingZeroPreserved() {
        val zero = HexCore2.dump(byteArrayOf(0x00))
        assertEquals("00", zero.compact)
        val full = HexCore2.dump(byteArrayOf(0xFF.toByte()))
        assertEquals("FF", full.compact)
    }

    /** 正例：分组宽度 2 时两字节并成一组，组间空格。 */
    @Test
    fun dumpGroupWidthTwo() {
        val out = HexCore2.dump(byteArrayOf(0x00, 0x1F, 0xA3.toByte(), 0xB7.toByte()), groupWidth = 2)
        assertEquals("001F A3B7", out.grouped)
        assertEquals("001FA3B7", out.compact)
        assertEquals(2, out.groupWidth)
        assertEquals(HexMark2.PLAIN, out.mark)
    }

    /** 正例：分组形态串解码回原字节序列，数码个数为 6。 */
    @Test
    fun parseGroupedString() {
        val out = HexCore2.parse("00 1F A3")
        assertEquals(listOf(0, 31, 163), out.bytes)
        assertEquals(6, out.digitCount)
        assertEquals(-1, out.invalidIndex)
        assertEquals(HexMark2.PLAIN, out.mark)
    }

    /** 正例：连续形态串解码与分组形态等价。 */
    @Test
    fun parseCompactString() {
        val out = HexCore2.parse("001FA3")
        assertEquals(listOf(0, 31, 163), out.bytes)
        assertEquals(6, out.digitCount)
        assertEquals(HexMark2.PLAIN, out.mark)
    }

    /** 正例：小写数码与大写同形折叠，解码一致。 */
    @Test
    fun parseMixedCaseLower() {
        val out = HexCore2.parse("1f a3")
        assertEquals(listOf(31, 163), out.bytes)
        assertEquals(HexMark2.PLAIN, out.mark)
    }

    /** 正例：转储再解码逐字节可逆，含满字节与高位字节。 */
    @Test
    fun roundTripEquality() {
        val bytes = byteArrayOf(1, 2, 3, 255.toByte(), 128.toByte())
        assertTrue(HexCore2.roundTrip(bytes))
    }

    /** 推定：单个数码高位补零凑整字节，记 ASSUMED 且留痕。 */
    @Test
    fun parseOddNibbleAssumed() {
        val out = HexCore2.parse("A")
        assertEquals(listOf(10), out.bytes)
        assertEquals(1, out.digitCount)
        assertEquals(HexMark2.ASSUMED, out.mark)
        assertEquals("数码数为奇数，高位补 0 凑整字节", out.issue)
    }

    /** 非法：非十六进制字符留下标 1，回执空表。 */
    @Test
    fun parseInvalidCharIndex() {
        val out = HexCore2.parse("0G")
        assertEquals(emptyList<Int>(), out.bytes)
        assertEquals(1, out.invalidIndex)
        assertEquals(HexMark2.INVALID, out.mark)
    }

    /** 非法：空串无可解码数码。 */
    @Test
    fun parseEmptyStringInvalid() {
        val out = HexCore2.parse("")
        assertEquals(emptyList<Int>(), out.bytes)
        assertEquals(HexMark2.INVALID, out.mark)
    }

    /** 非法：整串只有分隔符，剔除后数码为空。 */
    @Test
    fun parseOnlySeparatorsInvalid() {
        val out = HexCore2.parse(" - : ")
        assertEquals(emptyList<Int>(), out.bytes)
        assertEquals(HexMark2.INVALID, out.mark)
    }

    /** 非法：分隔符未放行时遇连字符留下标 2。 */
    @Test
    fun parseSeparatorNotAllowed() {
        val out = HexCore2.parse("00-1F", allowSeparators = false)
        assertEquals(emptyList<Int>(), out.bytes)
        assertEquals(2, out.invalidIndex)
        assertEquals(HexMark2.INVALID, out.mark)
    }

    /** 钳制：分组宽度小于 1 夹取到 1，记 CLAMPED 且留痕。 */
    @Test
    fun clampedGroupWidthZero() {
        val out = HexCore2.dump(byteArrayOf(1, 2), groupWidth = 0)
        assertEquals(1, out.groupWidth)
        assertEquals("01 02", out.grouped)
        assertEquals(HexMark2.CLAMPED, out.mark)
    }

    /** 统计：直出 / 推定 / 钳制 / 非法分项对账；Empty 基线全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = Hexvu2Stats2Recorder()
        recorder.recordDump(HexMark2.PLAIN)
        recorder.recordParse(HexMark2.ASSUMED)
        recorder.recordDump(HexMark2.CLAMPED)
        recorder.recordParse(HexMark2.INVALID)
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(2, snap.dumped)
        assertEquals(2, snap.parsed)
        assertEquals(1, snap.plainCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(Hexvu2Stats2.Empty, Hexvu2Stats2.snapshot(0, 0, 0, 0, 0, 0, 0))
    }
}
