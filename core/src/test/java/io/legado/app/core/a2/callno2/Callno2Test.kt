package io.legado.app.core.a2.callno2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * callno2 三件（CallNumberSorter2 / CallNoTokenizer2 / Callno2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：字母忽略大小写；分类号整数先比；小数段补零对齐逐位；
 * 著者号按整数；卷次纯数字按整数否则按串；键全等返回 0，稳定排序保同号先后；
 * 非法号排后，非法段下标逐项留痕。
 */
class Callno2Test {

    // —— 正例 ——

    /** 正例：带卷次后缀的规范号，PLAIN，各槽位落位。 */
    @Test
    fun plainWithVolume() {
        val recorder = Callno2Stats2Recorder()
        val r = CallNumberSorter2.parse("I247.57:2")
        recorder.record(r.mark)
        assertEquals("I", r.letters)
        assertEquals(247, r.classInteger)
        assertEquals("57", r.classFraction)
        assertNull(r.cutter)
        assertEquals("2", r.volume)
        assertEquals(CallnoMark2.PLAIN, r.mark)
    }

    /** 正例：字母忽略大小写，两条键全等比较为 0。 */
    @Test
    fun letterCaseInsensitiveEqual() {
        assertEquals(0, CallNumberSorter2.compare("i247.57", "I247.57"))
    }

    /** 正例：分类字母序 I 先于 K。 */
    @Test
    fun letterOrder() {
        assertEquals(-1, CallNumberSorter2.compare("I247.57", "K820.7"))
    }

    /** 正例：小数段补零对齐，57 小于 6（570 对 600）。 */
    @Test
    fun fractionOrder() {
        assertEquals(-1, CallNumberSorter2.compare("I247.57", "I247.6"))
    }

    /** 正例：著者号按整数比较，123 大于 45。 */
    @Test
    fun cutterNumericOrder() {
        assertEquals(1, CallNumberSorter2.compare("I247.57/123", "I247.57/45"))
    }

    /** 正例：卷次按整数比较，1 小于 2。 */
    @Test
    fun volumeNumericOrder() {
        assertEquals(-1, CallNumberSorter2.compare("I247.57:1", "I247.57:2"))
    }

    /** 正例：同号保序，稳定排序后两条 B10 保持输入先后。 */
    @Test
    fun stableTiePreservesOrder() {
        val recorder = Callno2Stats2Recorder()
        val sorted = CallNumberSorter2.sort(listOf("B10", "A20", "B10"))
        recorder.recordSortedList()
        assertEquals(listOf("A20", "B10", "B10"), sorted)
        assertEquals(1, recorder.snapshot().sortedLists)
    }

    /** 正例：分词辅助件切出字母段、整数段、小数段。 */
    @Test
    fun tokenizeHelper() {
        val tokens = CallNoTokenizer2.tokenize("I247.57")
        assertEquals(true, tokens[0] is CallToken2.Letter)
        assertEquals(247, (tokens[1] as CallToken2.IntSeg).value)
        assertEquals("57", (tokens[2] as CallToken2.FracSeg).digits)
    }

    // —— 边界 ——

    /** 边界：全角字母数字与全角点钳制为半角，标 CLAMPED。 */
    @Test
    fun fullWidthClamped() {
        val recorder = Callno2Stats2Recorder()
        val r = CallNumberSorter2.parse("Ｉ２４７．５７")
        recorder.record(r.mark)
        assertEquals(CallnoMark2.CLAMPED, r.mark)
        assertEquals("I", r.letters)
        assertEquals(247, r.classInteger)
        assertEquals("57", r.classFraction)
        assertEquals(1, recorder.snapshot().clampedCount)
    }

    /** 边界：缺卷次后缀，按无卷次同号挂接，标 ASSUMED。 */
    @Test
    fun missingVolumeAssumed() {
        val recorder = Callno2Stats2Recorder()
        val r = CallNumberSorter2.parse("I247.57")
        recorder.record(r.mark)
        assertEquals(CallnoMark2.ASSUMED, r.mark)
        assertNull(r.volume)
        assertEquals(1, recorder.snapshot().assumedCount)
    }

    /** 边界：括号卷次后缀解析为中文分册名。 */
    @Test
    fun parenthesizedVolume() {
        val r = CallNumberSorter2.parse("I247.57(上)")
        assertEquals("上", r.volume)
        assertEquals(CallnoMark2.PLAIN, r.mark)
    }

    /** 边界：混合著者号与小数段的整表排序次序正确。 */
    @Test
    fun mixedListSortOrder() {
        val sorted = CallNumberSorter2.sort(listOf("I247.57/10", "I247.6", "I247.57/2"))
        assertEquals(listOf("I247.57/2", "I247.57/10", "I247.6"), sorted)
    }

    // —— 非法 ——

    /** 非法：空串判 INVALID。 */
    @Test
    fun emptyInputInvalid() {
        val recorder = Callno2Stats2Recorder()
        val r = CallNumberSorter2.parse("   ")
        recorder.record(r.mark)
        assertEquals(CallnoMark2.INVALID, r.mark)
        assertEquals(1, recorder.snapshot().invalidCount)
    }

    /** 非法：无字母段判 INVALID。 */
    @Test
    fun missingLettersInvalid() {
        val r = CallNumberSorter2.parse("247.57")
        assertEquals(CallnoMark2.INVALID, r.mark)
        assertEquals("", r.letters)
    }

    /** 非法：混入非法字符，下标逐项留痕。 */
    @Test
    fun illegalSegmentInvalid() {
        val r = CallNumberSorter2.parse("I24@7.57")
        assertEquals(CallnoMark2.INVALID, r.mark)
        assertEquals(true, r.invalidSegments.contains(2))
    }
}
