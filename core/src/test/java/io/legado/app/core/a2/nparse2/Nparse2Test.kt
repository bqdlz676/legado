package io.legado.app.core.a2.nparse2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * nparse2 四件（Model / NparseRules2 / NparseCore2 / NparseStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：万 / 亿 / k / K / M 后缀落量级；百分比留痕；
 * 区间多分隔符切分；溢出与空串判非法；区间反转标 CLAMPED；统计分项对账。
 */
class Nparse2Test {

    /** 正例：纯数字 42 解析为 42，无后缀无百分号。 */
    @Test
    fun plainDigits() {
        val out = NparseCore2.parse("42")
        assertEquals(42L, out.value)
        assertNull(out.suffix)
        assertTrue(!out.percent)
        assertEquals(NparseMark2.PLAIN, out.mark)
    }

    /** 正例：1.5 万 → 15000。 */
    @Test
    fun wanSuffix() {
        val out = NparseCore2.parse("1.5万")
        assertEquals(15000L, out.value)
        assertEquals("万", out.suffix)
    }

    /** 正例：2 亿 → 200000000。 */
    @Test
    fun yiSuffix() {
        val out = NparseCore2.parse("2亿")
        assertEquals(200000000L, out.value)
        assertEquals("亿", out.suffix)
    }

    /** 正例：3k → 3000。 */
    @Test
    fun kiloSuffix() {
        val out = NparseCore2.parse("3k")
        assertEquals(3000L, out.value)
        assertEquals("k", out.suffix)
    }

    /** 正例：1M → 1000000。 */
    @Test
    fun megaSuffix() {
        val out = NparseCore2.parse("1M")
        assertEquals(1000000L, out.value)
        assertEquals("M", out.suffix)
    }

    /** 正例：50% → 50，百分号留痕。 */
    @Test
    fun percentSuffix() {
        val out = NparseCore2.parse("50%")
        assertEquals(50L, out.value)
        assertTrue(out.percent)
    }

    /** 正例：波浪区间 1~10 上下界落位。 */
    @Test
    fun rangeTilde() {
        val range = NparseCore2.parseRange("1~10")
        assertEquals(1L, range.low)
        assertEquals(10L, range.high)
        assertTrue(!range.invalid)
    }

    /** 正例：短横区间 3-5。 */
    @Test
    fun rangeDash() {
        val range = NparseCore2.parseRange("3-5")
        assertEquals(3L, range.low)
        assertEquals(5L, range.high)
    }

    /** 正例：中文连词区间 100到200。 */
    @Test
    fun rangeDao() {
        val range = NparseCore2.parseRange("100到200")
        assertEquals(100L, range.low)
        assertEquals(200L, range.high)
    }

    /** 边界：0 解析为 0。 */
    @Test
    fun zeroValue() {
        assertEquals(0L, NparseCore2.parse("0").value)
    }

    /** 边界：0.5 万 → 5000，小数乘量级后落 Long。 */
    @Test
    fun fractionWan() {
        assertEquals(5000L, NparseCore2.parse("0.5万").value)
    }

    /** 推定：首尾空白剥离后成功，标 ASSUMED。 */
    @Test
    fun trimmedInputIsAssumed() {
        val out = NparseCore2.parse(" 42 ")
        assertEquals(42L, out.value)
        assertEquals(NparseMark2.ASSUMED, out.mark)
    }

    /** 钳制：区间下界大于上界，标 CLAMPED 且 invalid。 */
    @Test
    fun reversedRangeIsClamped() {
        val range = NparseCore2.parseRange("10~3")
        assertEquals(10L, range.low)
        assertEquals(3L, range.high)
        assertEquals(NparseMark2.CLAMPED, range.mark)
        assertTrue(range.invalid)
    }

    /** 非法：空串、纯字母、溢出 Long、多分隔符区间均判 INVALID。 */
    @Test
    fun emptyGarbageOverflowMultiSepInvalid() {
        assertTrue(NparseCore2.parse("").value == null)
        assertEquals(NparseMark2.INVALID, NparseCore2.parse("").mark)

        val garbage = NparseCore2.parse("abc")
        assertEquals(NparseMark2.INVALID, garbage.mark)
        assertNull(garbage.value)

        val overflow = NparseCore2.parse("99999999999999999999亿")
        assertEquals(NparseMark2.INVALID, overflow.mark)
        assertNull(overflow.value)

        val multiSep = NparseCore2.parseRange("1-3-5")
        assertTrue(multiSep.invalid)
        assertEquals(NparseMark2.INVALID, multiSep.mark)
    }

    /** 统计：单值 / 区间 / 百分比 / 后缀 / 钳制分项对账。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = NparseStats2Recorder()
        recorder.recordNum(NparseCore2.parse("42"))
        recorder.recordNum(NparseCore2.parse("1.5万"))
        recorder.recordNum(NparseCore2.parse("50%"))
        recorder.recordRange(NparseCore2.parseRange("1~10"))
        recorder.recordRange(NparseCore2.parseRange("10~3"))
        val stats = recorder.snapshot()
        assertEquals(5, stats.rounds)
        assertEquals(3, stats.parsedCount)
        assertEquals(2, stats.rangeCount)
        assertEquals(1, stats.percentCount)
        assertEquals(1, stats.suffixCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, NparseStats2.Empty.assumedCount)
    }
}
