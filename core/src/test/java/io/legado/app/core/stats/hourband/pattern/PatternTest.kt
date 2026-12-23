package io.legado.app.core.stats.hourband.pattern

import io.legado.app.core.stats.hourband.dist.HourHistogram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pattern 子包单测：六档边界含等号、折档归并、全零占比、短句非空与句式、留痕计数。
 * 纯 JVM；只写不跑，编译留待云端 CI。偏移 0，毫秒即 UTC 时刻。
 */
class PatternTest {

    private fun entry(hour: Int, seconds: Long) =
        HourHistogram.Entry(hour.toLong() * 3_600_000L, seconds)

    /** 3 点 100（夜间）、9 点 300（上午）、21 点 600（黄昏）。 */
    private fun mainHistogram(): HourHistogram = HourHistogram.build(
        listOf(entry(3, 100), entry(9, 300), entry(21, 600)),
        0,
    )

    // —— 六档边界（含等号）——

    @Test
    fun `夜间边界 23 与 4 归夜间`() {
        assertEquals(PatternBand.NIGHT, PatternBand.bandOf(23))
        assertEquals(PatternBand.NIGHT, PatternBand.bandOf(4))
        assertTrue(PatternBand.NIGHT.wrapsMidnight)
    }

    @Test
    fun `清晨边界 5 与 7 归清晨`() {
        assertEquals(PatternBand.DAWN, PatternBand.bandOf(5))
        assertEquals(PatternBand.DAWN, PatternBand.bandOf(7))
    }

    @Test
    fun `上午边界 8 与 11 归上午`() {
        assertEquals(PatternBand.FORENOON, PatternBand.bandOf(8))
        assertEquals(PatternBand.FORENOON, PatternBand.bandOf(11))
    }

    @Test
    fun `午间边界 12 与 13 归午间`() {
        assertEquals(PatternBand.NOON, PatternBand.bandOf(12))
        assertEquals(PatternBand.NOON, PatternBand.bandOf(13))
    }

    @Test
    fun `下午边界 14 与 17 归下午`() {
        assertEquals(PatternBand.AFTERNOON, PatternBand.bandOf(14))
        assertEquals(PatternBand.AFTERNOON, PatternBand.bandOf(17))
    }

    @Test
    fun `黄昏边界 18 与 22 归黄昏`() {
        assertEquals(PatternBand.DUSK, PatternBand.bandOf(18))
        assertEquals(PatternBand.DUSK, PatternBand.bandOf(22))
    }

    @Test
    fun `六档覆盖 24 格不重不漏`() {
        val bands = (0 until 24).map { PatternBand.bandOf(it) }
        assertEquals(24, bands.size)
        assertEquals(6, bands.distinct().size)
    }

    // —— 折档归并与占比 ——

    @Test
    fun `折档秒数按边界归并正确`() {
        val slices = PatternSplit.of(mainHistogram())
        val byBand = slices.associateBy { it.band }
        assertEquals(100, byBand.getValue(PatternBand.NIGHT).seconds)
        assertEquals(300, byBand.getValue(PatternBand.FORENOON).seconds)
        assertEquals(600, byBand.getValue(PatternBand.DUSK).seconds)
        assertEquals(1, byBand.getValue(PatternBand.FORENOON).count)
    }

    @Test
    fun `全零折档占比全 0`() {
        val empty = PatternSplit.of(HourHistogram.build(emptyList(), 0))
        assertTrue(empty.all { it.share == 0.0 })
        assertTrue(empty.all { it.seconds == 0L })
    }

    // —— 读法短句 ——

    @Test
    fun `读法短句恒非空`() {
        val note = PatternNote.of(PatternSplit.of(mainHistogram()))
        assertTrue(note.isNotEmpty())
        assertTrue(note.startsWith("多在"))
    }

    @Test
    fun `夜间最多给多在夜间阅读句式`() {
        val nightHeavy = HourHistogram.build(
            listOf(entry(23, 400), entry(2, 400), entry(0, 400), entry(12, 50)),
            0,
        )
        assertEquals("多在夜间阅读", PatternNote.of(PatternSplit.of(nightHeavy)))
    }

    @Test
    fun `全零读法走兜底句`() {
        val empty = PatternSplit.of(HourHistogram.build(emptyList(), 0))
        assertEquals("暂无阅读时段记录", PatternNote.of(empty))
    }

    // —— 留痕 ——

    @Test
    fun `留痕记录参与条数丢弃数与全零标记`() {
        val trace = HourTrace.from(mainHistogram())
        assertEquals(3, trace.totalEntries)
        assertEquals(0, trace.discarded)
        assertFalse(trace.allZero)

        val emptyTrace = HourTrace.from(HourHistogram.build(emptyList(), 0))
        assertEquals(0, emptyTrace.totalEntries)
        assertEquals(0, emptyTrace.discarded)
        assertTrue(emptyTrace.allZero)
    }
}
