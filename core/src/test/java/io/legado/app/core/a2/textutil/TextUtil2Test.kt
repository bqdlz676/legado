package io.legado.app.core.a2.textutil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * textutil 三包件（Normalize / Cjk / UtilStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：空白折叠、全半角互转、连续同标点折叠；空串返空标 emptyInput；
 * 繁简表内归并、表外原样返标 unmapped 不猜写；表规模 ≥200 对；统计快照对账。
 */
class TextUtil2Test {

    /** 正常：连续空白（空格 / 换行）折叠为单空格并去首尾。 */
    @Test
    fun whitespaceCollapsedToSingleSpace() {
        val result = Normalize.apply("a  b\n c")
        assertFalse(result.emptyInput)
        assertEquals("a b c", result.text)
    }

    /** 正常：全角 ASCII 与全角标点转半角。 */
    @Test
    fun fullwidthConvertedToHalfwidth() {
        assertEquals("ABC!", Normalize.toHalfWidth("ＡＢＣ！"))
    }

    /** 正常：半角 ASCII 回转全角，与半角转换对称。 */
    @Test
    fun halfwidthConvertedToFullwidth() {
        assertEquals("ＡＢＣ", Normalize.toFullWidth("ABC"))
    }

    /** 边界：连续同标点折叠为一个；不同标点不合并。 */
    @Test
    fun repeatedPunctuationFolded() {
        assertEquals("哇！", Normalize.apply("哇！！！").text)
        assertEquals("?", Normalize.apply("???").text)
        assertEquals("a,b", Normalize.apply("a，，b").text)
    }

    /** 非法输入：null 与纯空白入参返空串并标 emptyInput。 */
    @Test
    fun nullOrBlankMarksEmptyInput() {
        val nullResult = Normalize.apply(null)
        assertTrue(nullResult.emptyInput)
        assertEquals("", nullResult.text)
        val blankResult = Normalize.apply("   ")
        assertTrue(blankResult.emptyInput)
        assertEquals("", blankResult.text)
    }

    /** 正常：表内繁体单字归并为简体，unmapped 为 false。 */
    @Test
    fun knownTraditionalCharConverts() {
        val result = Cjk.convert('說')
        assertEquals('说', result.char)
        assertFalse(result.unmapped)
    }

    /** 非法输入：表外字符原样返回并标 unmapped，不猜写形近字。 */
    @Test
    fun unknownCharReturnedUnmapped() {
        val result = Cjk.convert('a')
        assertEquals('a', result.char)
        assertTrue(result.unmapped)
    }

    /** 正常：整串逐字转换，未映射字数计数准确，字序不变。 */
    @Test
    fun batchConversionCountsUnmapped() {
        val batch = Cjk.convert("說a")
        assertEquals("说a", batch.text)
        assertEquals(1, batch.unmappedCount)
    }

    /** 边界：映射表规模 ≥200 对，满足派单下限。 */
    @Test
    fun tableHasAtLeastTwoHundredPairs() {
        assertTrue(Cjk.tableSize >= 200)
    }

    /** 正常：归一化不动普通汉字与词义，只规整形态。 */
    @Test
    fun plainChinesePreserved() {
        assertEquals("中文段落", Normalize.apply("中文段落").text)
    }

    /** 边界：全角空格随半角化折叠为普通空格。 */
    @Test
    fun fullwidthSpaceTreatedAsWhitespace() {
        assertEquals("a b", Normalize.apply("a　　b").text)
    }

    /** 边界：Empty 快照四项归零。 */
    @Test
    fun utilStatsEmptyZeroed() {
        assertEquals(0L, UtilStats.Empty.normalizeCalls)
        assertEquals(0L, UtilStats.Empty.cjkCalls)
        assertEquals(0L, UtilStats.Empty.unmapped)
        assertEquals(0L, UtilStats.Empty.emptyInput)
    }

    /** 对账：四类计数与逐条记录一致。 */
    @Test
    fun recorderSnapshotMatches() {
        val recorder = UtilStatsRecorder()
        recorder.recordNormalize()
        recorder.recordCjk()
        recorder.recordUnmapped()
        recorder.recordEmptyInput()
        val stats = recorder.snapshot()
        assertEquals(1L, stats.normalizeCalls)
        assertEquals(1L, stats.cjkCalls)
        assertEquals(1L, stats.unmapped)
        assertEquals(1L, stats.emptyInput)
    }
}
