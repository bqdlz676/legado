package io.legado.app.core.a2.strokes2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * strokes2 三件（Count / Sort / StrokeStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：表内字返笔画数；表外字返 -1 标 unmapped 不默认 0；
 * 排序按笔画升序、同画按部首名次、部首缺失置末标 noRadical；两级键相等按码点兜底且
 * 次序稳定；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Strokes2Test {

    /** 正常：表内字查到笔画数，非表外非作废。 */
    @Test
    fun knownCharReturnsStrokeCount() {
        val outcome = StrokeCounter.count('木')
        assertEquals(4, outcome.strokes)
        assertFalse(outcome.unmapped)
        assertFalse(outcome.invalid)
    }

    /** 非法（表外）：查无笔画数返 -1，标 unmapped，不默认 0。 */
    @Test
    fun unmappedCharReturnsMinusOne() {
        val outcome = StrokeCounter.count('龘')
        assertEquals(-1, outcome.strokes)
        assertTrue(outcome.unmapped)
    }

    /** 边界：整串逐字查询，顺序与原串一致。 */
    @Test
    fun countTextPreservesOrder() {
        val outcomes = StrokeCounter.countText("山水")
        assertEquals(listOf(3, 4), outcomes.map { it.strokes })
    }

    /** 正常：排序按笔画数从少到多。 */
    @Test
    fun sortAscendsByStrokeCount() {
        val result = StrokeSorter.sort(
            listOf(
                StrokeEntry('木', 4, "木"),
                StrokeEntry('人', 2, "人"),
                StrokeEntry('石', 5, "石"),
                StrokeEntry('山', 3, "山"),
            ),
        )
        assertEquals(listOf('人', '山', '木', '石'), result.entries.map { it.entry.char })
    }

    /** 正常：同笔画按部首名次升序（口部名次先于山部）。 */
    @Test
    fun sameStrokeOrdersByRadicalRank() {
        val result = StrokeSorter.sort(
            listOf(StrokeEntry('山', 3, "山"), StrokeEntry('口', 3, "口")),
        )
        assertEquals(listOf('口', '山'), result.entries.map { it.entry.char })
    }

    /** 边界：同笔画内部首缺失条目置末，并标 noRadical。 */
    @Test
    fun missingRadicalGoesLastMarked() {
        val result = StrokeSorter.sort(
            listOf(
                StrokeEntry('外', 5, null),
                StrokeEntry('石', 5, "石"),
            ),
        )
        assertEquals(listOf('石', '外'), result.entries.map { it.entry.char })
        assertTrue(result.entries.last().noRadical)
        assertEquals(1, result.noRadicalCount)
    }

    /** 正常：笔画与部首两级键都相等时，按字符码点升序兜底（三级全序，不依赖输入顺序）。 */
    @Test
    fun equalKeysFallBackToCodepoint() {
        val first = StrokeEntry('人', 2, "人")
        val second = StrokeEntry('入', 2, "人")
        // 码点：人 U+4EBA < 入 U+5165，故人先于入；输入倒序也应归一为码点序。
        val result = StrokeSorter.sort(listOf(second, first))
        assertEquals(listOf(first, second), result.entries.map { it.entry })
    }

    /** 对账：查询计数分流到 unmapped，有效字进分布。 */
    @Test
    fun statsSplitUnmappedAndDistribution() {
        val recorder = StrokeStatsRecorder()
        recorder.recordQuery(StrokeCounter.count('木'))
        recorder.recordQuery(StrokeCounter.count('龘'))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.queryCount)
        assertEquals(1L, stats.unmappedCount)
        assertEquals(mapOf(4 to 1L), stats.distribution)
    }

    /** 对账：排序支路累加 noRadical 条目数。 */
    @Test
    fun statsCountNoRadicalFromSort() {
        val recorder = StrokeStatsRecorder()
        recorder.recordSort(
            StrokeSorter.sort(
                listOf(
                    StrokeEntry('外', 5, null),
                    StrokeEntry('石', 5, "石"),
                ),
            ),
        )
        assertEquals(1L, recorder.snapshot().noRadicalCount)
    }

    /** 边界：非汉字字符同样走表外回落，返 -1。 */
    @Test
    fun nonCjkCharIsUnmapped() {
        val outcome = StrokeCounter.count('A')
        assertEquals(-1, outcome.strokes)
        assertTrue(outcome.unmapped)
    }

    /** 兜底：空基线各项归零、分布为空。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = StrokeStatsRecorder().snapshot()
        assertEquals(StrokeStats.Empty, stats)
        assertTrue(stats.distribution.isEmpty())
    }

    /** 正常：同画不同部首，部首名次靠前者在前。 */
    @Test
    fun radicalRankBreaksTieAcrossEntries() {
        val result = StrokeSorter.sort(
            listOf(
                StrokeEntry('田', 5, "田"),
                StrokeEntry('石', 5, "石"),
                StrokeEntry('白', 5, "白"),
            ),
        )
        // 白部 10、石部 12、田部 9 → 田(9)、白(10)、石(12)
        assertEquals(listOf('田', '白', '石'), result.entries.map { it.entry.char })
    }
}
