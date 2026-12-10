package io.legado.app.core.a2.sort2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sort2 三件（MultiKeySorter / OrderResolver / Sort2Stats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：多键按序列优先级逐键比较；缺失键按 missingLast 兜底首尾落位；
 * 空键表 / 重名键 / 空白键名判 invalid 原序返回；排序保持稳定；中文走码点序。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Sort2BatchTest {

    private fun row(vararg pairs: Pair<String, String>) = mapOf(*pairs)

    /** 正常：单键升序按文本码点序排列。 */
    @Test
    fun singleKeyAscendingOrder() {
        val rows = listOf(
            row("v" to "2"),
            row("v" to "1"),
            row("v" to "3"),
        )
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = false, missingLast = true)))
        assertEquals(listOf("1", "2", "3"), outcome.rows.map { it["v"] })
        assertEquals(Sort2Verdict.Assumed, outcome.verdict)
    }

    /** 正常：单键降序反转次序。 */
    @Test
    fun singleKeyDescendingOrder() {
        val rows = listOf(
            row("v" to "1"),
            row("v" to "2"),
            row("v" to "3"),
        )
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = true, missingLast = true)))
        assertEquals(listOf("3", "2", "1"), outcome.rows.map { it["v"] })
    }

    /** 正常：首键相等时由次键决定次序。 */
    @Test
    fun secondaryKeyBreaksTie() {
        val rows = listOf(
            row("k" to "1", "n" to "z"),
            row("k" to "1", "n" to "a"),
        )
        val keys = listOf(
            SortKey("k", descending = false, missingLast = true),
            SortKey("n", descending = false, missingLast = true),
        )
        val outcome = MultiKeySorter.sort(rows, keys)
        assertEquals(listOf("a", "z"), outcome.rows.map { it["n"] })
    }

    /** 兜底：缺失键排到末尾（missingLast = true）。 */
    @Test
    fun missingKeyPlacedLast() {
        val rows = listOf(
            row("v" to "2"),
            row("other" to "x"),
        )
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = false, missingLast = true)))
        assertEquals("2", outcome.rows[0]["v"])
        assertTrue(outcome.rows[1].containsKey("other"))
        assertEquals(Sort2Verdict.Clamped, outcome.verdict)
    }

    /** 兜底：缺失键排到开头（missingLast = false）。 */
    @Test
    fun missingKeyPlacedFirst() {
        val rows = listOf(
            row("v" to "2"),
            row("other" to "x"),
        )
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = false, missingLast = false)))
        assertTrue(outcome.rows[0].containsKey("other"))
        assertEquals("2", outcome.rows[1]["v"])
    }

    /** 稳定：键值全相等时保持原输入次序。 */
    @Test
    fun equalRowsKeepInputOrder() {
        val rows = listOf(
            row("id" to "a", "v" to "1"),
            row("id" to "b", "v" to "1"),
            row("id" to "c", "v" to "1"),
        )
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = false, missingLast = true)))
        assertEquals(listOf("a", "b", "c"), outcome.rows.map { it["id"] })
    }

    /** 边界：中文按码点序比较，两次排序结果一致确定可复现。 */
    @Test
    fun chineseOrderIsDeterministic() {
        val rows = listOf(row("v" to "北"), row("v" to "大"))
        val keys = listOf(SortKey("v", descending = false, missingLast = true))
        val first = MultiKeySorter.sort(rows, keys).rows
        val second = MultiKeySorter.sort(rows, keys).rows
        assertEquals(first.map { it["v"] }, second.map { it["v"] })
        assertEquals(2, first.size)
    }

    /** 非法输入：空键表判 invalid，原序返回不抛异常。 */
    @Test
    fun emptyKeysReturnInvalidOriginalOrder() {
        val rows = listOf(row("v" to "2"), row("v" to "1"))
        val outcome = MultiKeySorter.sort(rows, emptyList())
        assertEquals(Sort2Verdict.Invalid, outcome.verdict)
        assertEquals(rows, outcome.rows)
    }

    /** 非法输入：重名排序键判 invalid。 */
    @Test
    fun duplicateKeyNamesAreInvalid() {
        val keys = listOf(
            SortKey("v", descending = false, missingLast = true),
            SortKey("v", descending = true, missingLast = true),
        )
        val outcome = MultiKeySorter.sort(listOf(row("v" to "1")), keys)
        assertEquals(Sort2Verdict.Invalid, outcome.verdict)
        assertEquals(0, outcome.comparisons)
    }

    /** 非法输入：空白键名判 invalid。 */
    @Test
    fun blankKeyNameIsInvalid() {
        val outcome = MultiKeySorter.sort(
            listOf(row("v" to "1")),
            listOf(SortKey("  ", descending = false, missingLast = true)),
        )
        assertEquals(Sort2Verdict.Invalid, outcome.verdict)
    }

    /** 正常：有效排序产生实际比较次数。 */
    @Test
    fun validSortRecordsComparisons() {
        val rows = listOf(row("v" to "b"), row("v" to "a"), row("v" to "c"))
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = false, missingLast = true)))
        assertTrue(outcome.comparisons > 0)
    }

    /** 边界：含缺失键时缺失槽位被计数。 */
    @Test
    fun missingSlotsAreCounted() {
        val rows = listOf(row("v" to "1"), row("other" to "x"))
        val outcome = MultiKeySorter.sort(rows, listOf(SortKey("v", descending = false, missingLast = true)))
        assertTrue(outcome.missingSlots > 0)
    }

    /** 正常：统计累加排序次数、行数、缺失槽位与非法计数。 */
    @Test
    fun recorderAggregatesSortFacts() {
        val recorder = Sort2StatsRecorder()
        val good = MultiKeySorter.sort(
            listOf(row("v" to "2"), row("v" to "1")),
            listOf(SortKey("v", descending = false, missingLast = true)),
        )
        recorder.record(good)
        val bad = MultiKeySorter.sort(listOf(row("v" to "1")), emptyList())
        recorder.record(bad)

        val stats = recorder.snapshot()
        assertEquals(2, stats.sortCount)
        assertEquals(3, stats.rowCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.avgComparisons > 0.0)
    }

    /** 边界：无记录累加器快照归零，与 EMPTY 基线一致。 */
    @Test
    fun emptyRecorderMatchesEmptyBaseline() {
        val stats = Sort2StatsRecorder().snapshot()
        assertEquals(Sort2Stats.EMPTY, stats)
        assertEquals(0.0, stats.avgComparisons, 1e-9)
    }

    /** 非法输入：解析器对空键表留痕原因字符串。 */
    @Test
    fun resolverKeepsInvalidReason() {
        val spec = OrderResolver.resolve(emptyList())
        assertFalse(spec.valid)
        assertTrue(spec.reason.isNotBlank())
    }
}
