package io.legado.app.core.a2.baseconv2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * baseconv2 四件（ConvModel2 / ConvRules2 / ConvCore2 / Baseconv2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：2..36 互转；大数走 BigInteger；非法数码留下标；
 * 前导零剥离 / 补零对齐；进制越界夹取；符号保留；统计对账。
 */
class Baseconv2Test {

    /** 正例：二进制 1010 转十进制 10。 */
    @Test
    fun binaryToDecimal() {
        val out = ConvCore2.convert("1010", 2, 10)
        assertEquals("10", out.result)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：十进制 10 转二进制 1010，双向可逆；零值结果为 0。 */
    @Test
    fun decimalToBinary() {
        val out = ConvCore2.convert("10", 10, 2)
        assertEquals("1010", out.result)
        assertEquals(ConvMark2.PLAIN, out.mark)
        assertEquals("0", ConvCore2.convert("0", 10, 2).result)
    }

    /** 正例：十六进制 FF 转八进制 377；小写 ff 同形折叠。 */
    @Test
    fun hexToOctal() {
        val out = ConvCore2.convert("FF", 16, 8)
        assertEquals("377", out.result)
        assertEquals(ConvMark2.PLAIN, out.mark)
        assertEquals("255", ConvCore2.convert("ff", 16, 10).result)
    }

    /** 正例：八进制 377 转十六进制 FF。 */
    @Test
    fun octalToHex() {
        val out = ConvCore2.convert("377", 8, 16)
        assertEquals("FF", out.result)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：超大十进制数转十六进制，BigInteger 通路无长整型溢出。 */
    @Test
    fun bigDecimalToHex() {
        val out = ConvCore2.convert("123456789012345678901234567890", 10, 16)
        assertEquals("18EE90FF6C373E0EE4E3F0AD2", out.result)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：36 进制与十进制双向可逆：9IX ↔ 12345。 */
    @Test
    fun base36RoundTrip() {
        val back = ConvCore2.convert("9IX", 36, 10)
        assertEquals("12345", back.result)
        val forth = ConvCore2.convert("12345", 10, 36)
        assertEquals("9IX", forth.result)
    }

    /** 非法：数码值不小于源进制，留下标 1。 */
    @Test
    fun invalidDigitAboveRadix() {
        val out = ConvCore2.convert("12", 2, 10)
        assertNull(out.result)
        assertEquals(1, out.invalidIndex)
        assertEquals(ConvMark2.INVALID, out.mark)
    }

    /** 非法：含非数码字符 `?`，留下标 1。 */
    @Test
    fun invalidIllegalChar() {
        val out = ConvCore2.convert("1?", 10, 10)
        assertNull(out.result)
        assertEquals(1, out.invalidIndex)
        assertEquals(ConvMark2.INVALID, out.mark)
    }

    /** 非法：空源串无可解析数码。 */
    @Test
    fun blankSourceInvalid() {
        val out = ConvCore2.convert("", 10, 16)
        assertNull(out.result)
        assertEquals(ConvMark2.INVALID, out.mark)
    }

    /** 非法：仅符号位无可解析数码。 */
    @Test
    fun signOnlyInvalid() {
        val out = ConvCore2.convert("-", 10, 16)
        assertNull(out.result)
        assertEquals(ConvMark2.INVALID, out.mark)
    }

    /** 钳制：源进制小于 2 夹取到 2；目标进制大于 36 夹取到 36。 */
    @Test
    fun clampedRadixBounds() {
        val low = ConvCore2.convert("10", 1, 10)
        assertEquals(2, low.fromRadix)
        assertEquals("2", low.result)
        assertEquals(ConvMark2.CLAMPED, low.mark)
        val high = ConvCore2.convert("10", 10, 37)
        assertEquals(36, high.toRadix)
        assertEquals("A", high.result)
        assertEquals(ConvMark2.CLAMPED, high.mark)
    }

    /** 正例：负号保留到结果串。 */
    @Test
    fun negativePreserved() {
        val out = ConvCore2.convert("-10", 10, 2)
        assertEquals("-1010", out.result)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 推定：默认口径剥离前导零，记 ASSUMED 并留痕。 */
    @Test
    fun leadingZerosStrippedAssumed() {
        val out = ConvCore2.convert("00010", 10, 2)
        assertEquals("1010", out.result)
        assertEquals(ConvMark2.ASSUMED, out.mark)
        assertEquals("前导零 3 位已剥离", out.issue)
    }

    /** 边界：保留口径下结果按源串位宽补前导零对齐。 */
    @Test
    fun keepLeadingZerosPadded() {
        val out = ConvCore2.convert("0007", 10, 2, keepLeadingZeros = true)
        assertEquals("0111", out.result)
        assertEquals(ConvMark2.ASSUMED, out.mark)
    }

    /** 统计：直出 / 推定 / 钳制 / 非法分项对账；Empty 基线全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = Baseconv2Stats2Recorder()
        recorder.record(ConvCore2.convert("1010", 2, 10))
        recorder.record(ConvCore2.convert("0007", 10, 2, keepLeadingZeros = true))
        recorder.record(ConvCore2.convert("10", 1, 10))
        recorder.record(ConvCore2.convert("12", 2, 10))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(3, snap.converted)
        assertEquals(1, snap.plainCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(Baseconv2Stats2.Empty, Baseconv2Stats2.snapshot(0, 0, 0, 0, 0, 0))
    }
}
