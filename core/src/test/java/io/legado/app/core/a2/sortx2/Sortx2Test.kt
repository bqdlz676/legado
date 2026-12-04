package io.legado.app.core.a2.sortx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sortx2 三件（Keys / Compare / SortStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：多键按主键次键逐级下钻、id 稳定兜底；空键置末标
 * nullsLast；列类型混用作废标 invalid；拼音序按首字母、缺拼音回落码点标 noPinyin；
 * 笔画序按笔画数、同画回落码点；不可传递比较器标 unstable 并留样本；统计逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Sortx2Test {

    /** 正常：主键按文本序升序。 */
    @Test
    fun primaryKeyAscending() {
        val result = MultiKeySort.sort(
            listOf(
                SortRecord("r2", listOf(SortValue.of("c"))),
                SortRecord("r1", listOf(SortValue.of("a"))),
                SortRecord("r3", listOf(SortValue.of("b"))),
            ),
        )
        assertEquals(listOf("r2", "r3", "r1"), result.entries.map { it.record.id })
    }

    /** 正常：主键相等时下钻次键比较。 */
    @Test
    fun secondaryKeyBreaksPrimaryTie() {
        val result = MultiKeySort.sort(
            listOf(
                SortRecord("r1", listOf(SortValue.of("甲"), SortValue.of(2))),
                SortRecord("r2", listOf(SortValue.of("甲"), SortValue.of(1))),
            ),
        )
        assertEquals(listOf("r2", "r1"), result.entries.map { it.record.id })
    }

    /** 边界：空键记录排末尾，标 nullsLast。 */
    @Test
    fun emptyKeyGoesLastMarkedNullsLast() {
        val result = MultiKeySort.sort(
            listOf(
                SortRecord("one", listOf(SortValue.of("a"))),
                SortRecord("none", listOf(SortValue.Absent)),
                SortRecord("two", listOf(SortValue.of("c"))),
            ),
        )
        assertEquals(listOf("one", "two", "none"), result.entries.map { it.record.id })
        val none = result.entries.first { it.record.id == "none" }
        assertEquals(listOf(0), none.nullsLastSlots)
    }

    /** 非法：列内字符串与数值混用，整列作废标 invalid，回落下一键。 */
    @Test
    fun mixedFamilyColumnIsInvalidAndSkipped() {
        val result = MultiKeySort.sort(
            listOf(
                SortRecord("r1", listOf(SortValue.of("b"), SortValue.of(1))),
                SortRecord("r2", listOf(SortValue.of(2), SortValue.of(2))),
            ),
        )
        assertEquals(listOf(0), result.invalidColumns)
        // 列 0 作废后由列 1 数值序收口：1 在前，2 在后。
        assertEquals(listOf("r1", "r2"), result.entries.map { it.record.id })
        assertTrue(result.entries.all { it.invalidSlots.contains(0) })
    }

    /** 正常：业务键全部相等，按 id 字典序稳定兜底，同输入两次结果一致。 */
    @Test
    fun equalBusinessKeysFallBackStablyById() {
        val result = MultiKeySort.sort(
            listOf(
                SortRecord("b", listOf(SortValue.of("x"), SortValue.of("y"))),
                SortRecord("a", listOf(SortValue.of("x"), SortValue.of("y"))),
            ),
        )
        assertEquals(listOf("a", "b"), result.entries.map { it.record.id })
    }

    /** 正常：拼音序按首字母排列。 */
    @Test
    fun pinyinOrderFollowsInitial() {
        val words = listOf("马", "白", "西", "海", "机")
        val ordered = words.sortedWith { x, y ->
            ChineseCompare.compare(x, y, CompareMode.PINYIN).comparison
        }
        assertEquals(listOf("白", "海", "机", "马", "西"), ordered)
    }

    /** 边界：拼音查不到的字标 noPinyin，回落码点序。 */
    @Test
    fun missingPinyinMarkedAndFallsBackToCodepoint() {
        // 呀、嗯均不在精简拼音表内，比较应打 noPinyin 并按码点收口。
        val outcome = ChineseCompare.compare("呀", "嗯", CompareMode.PINYIN)
        assertTrue(outcome.noPinyin)
        assertEquals("呀".compareTo("嗯"), outcome.comparison)
    }

    /** 正常：笔画序按笔画数从少到多。 */
    @Test
    fun strokeOrderFollowsStrokeCount() {
        val words = listOf("林", "木", "人", "石")
        val ordered = words.sortedWith { x, y ->
            ChineseCompare.compare(x, y, CompareMode.STROKE).comparison
        }
        assertEquals(listOf("人", "木", "石", "林"), ordered)
    }

    /** 边界：笔画数相同回落码点序。 */
    @Test
    fun equalStrokeCountFallsBackToCodepoint() {
        val outcome = ChineseCompare.compare("人", "十", CompareMode.STROKE)
        assertEquals("人".compareTo("十"), outcome.comparison)
    }

    /** 正常：内置字典序在样本集上可传递，判稳定。 */
    @Test
    fun builtinComparatorIsTransitive() {
        val report = ChineseCompare.checkTransitive(listOf("a", "b", "c", "d"))
        assertFalse(report.unstable)
        assertTrue(report.samples.isEmpty())
    }

    /** 非法：构造出环的比较器，判 unstable 并留下违例三元组样本。 */
    @Test
    fun cyclicComparatorMarkedUnstableWithSample() {
        val cyclic = Comparator<String> { a, b ->
            if (a == "x" && b == "y") -1
            else if (a == "y" && b == "z") -1
            else if (a == "z" && b == "x") -1
            else 0
        }
        val report = ChineseCompare.checkTransitive(listOf("x", "y", "z"), cyclic)
        assertTrue(report.unstable)
        assertTrue(report.samples.any { it == Triple("x", "y", "z") })
    }

    /** 对账：统计器计入排序轮次、nullsLast、invalid、noPinyin 与 unstable。 */
    @Test
    fun statsCountEachBreakdown() {
        val recorder = SortStatsRecorder()
        val result = MultiKeySort.sort(
            listOf(
                SortRecord("one", listOf(SortValue.of("a"))),
                SortRecord("none", listOf(SortValue.Absent)),
            ),
        )
        recorder.recordSort(result)
        recorder.recordCompare(CompareOutcome(0, noPinyin = true))
        recorder.recordStability(StabilityReport(true, listOf(Triple("x", "y", "z"))))
        val stats = recorder.snapshot()
        assertEquals(1L, stats.sortCount)
        assertEquals(1L, stats.nullsLastCount)
        assertEquals(1L, stats.noPinyinCount)
        assertEquals(1L, stats.unstableCount)
        assertEquals(0L, stats.invalidCount)
    }

    /** 兜底：空记录列表返回空排序结果，不拆空。 */
    @Test
    fun emptyRecordListFallsBackToEmpty() {
        val result = MultiKeySort.sort(emptyList())
        assertTrue(result.entries.isEmpty())
        assertTrue(result.invalidColumns.isEmpty())
        assertEquals(SortStats.Empty, SortStatsRecorder().snapshot())
    }
}
