package io.legado.app.core.a2.radical2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * radical2 三件（Model / RadicalIndex2 / RadicalStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：部首码排序三级键（码 → 笔画 → 码点）；闭区间查询；
 * 表外汉字 ASSUMED、非汉字 INVALID、负下界钳制、倒置区间非法；统计逐项对账。
 */
class Radical2Test {

    /** 正例：表内字查到部首、部首码与笔画数，标 PLAIN。 */
    @Test
    fun lookupKnownCharPlain() {
        val outcome = RadicalIndex2.lookup('木')
        assertEquals("木", outcome.entry?.radical)
        assertEquals(6, outcome.entry?.code)
        assertEquals(4, outcome.entry?.strokes)
        assertEquals(RadicalMark2.PLAIN, outcome.mark)
    }

    /** 正例：口部部首码为 2。 */
    @Test
    fun lookupKnownRadicalCode() {
        val outcome = RadicalIndex2.lookup('口')
        assertEquals(2, outcome.entry?.code)
    }

    /** 正例：排序按部首码升序。 */
    @Test
    fun sortByCodeAsc() {
        val result = RadicalIndex2.sort(
            listOf(
                RadicalEntry('山', "山", 4, 3),
                RadicalEntry('人', "人", 1, 2),
                RadicalEntry('口', "口", 2, 3),
            ),
        )
        assertEquals(listOf('人', '口', '山'), result.entries.map { it.char })
    }

    /** 正例：同部首按笔画数升序。 */
    @Test
    fun sameCodeTieByStrokes() {
        val result = RadicalIndex2.sort(
            listOf(
                RadicalEntry('林', "木", 6, 8),
                RadicalEntry('木', "木", 6, 4),
            ),
        )
        assertEquals(listOf('木', '林'), result.entries.map { it.char })
    }

    /** 边界：同部首同笔画按码点升序兜底。 */
    @Test
    fun sameCodeStrokeTieByCodepoint() {
        val result = RadicalIndex2.sort(
            listOf(
                RadicalEntry('曰', "日", 5, 4),
                RadicalEntry('日', "日", 5, 4),
            ),
        )
        assertEquals(listOf('日', '曰'), result.entries.map { it.char })
    }

    /** 正例：闭区间 [4,5] 只落 4 画与 5 画条目。 */
    @Test
    fun rangeReturnsInBounds() {
        assertEquals(20, RadicalIndex2.allEntries().size)
        val result = RadicalIndex2.range(4, 5)
        assertEquals(
            setOf('日', '木', '水', '火', '田', '白', '目', '石', '禾', '汉'),
            result.entries.map { it.char }.toSet(),
        )
        assertTrue(result.outOfRange >= 0)
    }

    /** 边界：下界 3 含 3 画条目（口 / 土 / 山）。 */
    @Test
    fun lowerBoundInclusive() {
        val result = RadicalIndex2.range(3, 5)
        assertTrue(result.entries.any { it.char == '口' })
        assertTrue(result.entries.any { it.char == '山' })
    }

    /** 边界：上界 5 含 5 画条目（汉）。 */
    @Test
    fun upperBoundInclusive() {
        val result = RadicalIndex2.range(4, 5)
        assertTrue(result.entries.any { it.char == '汉' })
    }

    /** 正例：按部首码 7 只取水部条目。 */
    @Test
    fun byCodeFiltersRadical() {
        val entries = RadicalIndex2.byCode(7)
        assertEquals(setOf('水', '海', '汉'), entries.map { it.char }.toSet())
    }

    /** 正例：合体字归到部件部首（林归木部）。 */
    @Test
    fun compoundKeepsComponentRadical() {
        val outcome = RadicalIndex2.lookup('林')
        assertEquals("木", outcome.entry?.radical)
        assertEquals(6, outcome.entry?.code)
    }

    /** 非法（表外汉字）：条目为 null，标 ASSUMED 兜底而非当无部首字。 */
    @Test
    fun unknownCjkAssumed() {
        val outcome = RadicalIndex2.lookup('龘')
        assertNull(outcome.entry)
        assertEquals(RadicalMark2.ASSUMED, outcome.mark)
    }

    /** 边界：下界为负钳到 0，标 clamped，命中集合与从 0 起查一致。 */
    @Test
    fun negativeMinClamped() {
        val result = RadicalIndex2.range(-2, 5)
        assertTrue(result.clamped)
        assertEquals(RadicalIndex2.range(0, 5).entries.map { it.char }, result.entries.map { it.char })
    }

    /** 非法：上下界倒置判 invalid，结果为空。 */
    @Test
    fun minGreaterThanMaxInvalid() {
        val result = RadicalIndex2.range(8, 3)
        assertTrue(result.invalid)
        assertTrue(result.entries.isEmpty())
    }

    /** 边界：空入参排序返回空序列，不抛异常。 */
    @Test
    fun emptySortInput() {
        val result = RadicalIndex2.sort(emptyList())
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.inputCount)
    }

    /** 对账：查询三态分流，区间未命中累计；空基线各项归零。 */
    @Test
    fun statsSplitAndEmptyBaseline() {
        val recorder = RadicalStats2Recorder()
        recorder.recordLookup(RadicalIndex2.lookup('木'))
        recorder.recordLookup(RadicalIndex2.lookup('龘'))
        recorder.recordLookup(RadicalIndex2.lookup('A'))
        recorder.recordRange(RadicalIndex2.range(4, 5))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.lookups)
        assertEquals(1L, stats.plainCount)
        assertEquals(1L, stats.assumedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.rangeQueries)
        assertEquals(RadicalStats2.Empty, RadicalStats2Recorder().snapshot())
    }
}
