package io.legado.app.core.text.layout.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸带 / 刻度 / 统计单测：章区间半开累加、空书兜底不抛、刻度退化逐行、章界条数对账、最短最长章。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class BookTapeTicksStatsTest {

    /** 夹具：三章 3 / 5 / 2 行，全书 10 行；章区间 [0,3) [3,8) [8,10)。 */
    private fun fixture(): BookTape = BookTape.of(listOf(3, 5, 2))

    /** ① 章区间累加正确且半开：各章 [start,end) 拼接无重叠无空档；章界行归下一章。 */
    @Test
    fun `chapter intervals accumulate half open`() {
        val tape = fixture()
        assertEquals(10, tape.totalLines)
        assertEquals(3, tape.chapterCount)

        val ch0 = requireNotNull(tape.interval(0)) { "第 0 章区间应在场" }
        val ch1 = requireNotNull(tape.interval(1)) { "第 1 章区间应在场" }
        val ch2 = requireNotNull(tape.interval(2)) { "第 2 章区间应在场" }
        assertEquals(0, ch0.start)
        assertEquals(3, ch0.end)
        assertEquals(3, ch1.start)
        assertEquals(8, ch1.end)
        assertEquals(8, ch2.start)
        assertEquals(10, ch2.end)

        // 半开口径：行 3 不在第 0 章，落在第 1 章首行。
        assertEquals(0, tape.startLine(0))
        assertEquals(3, tape.endLine(0))
        assertEquals(3, tape.startLine(1))
    }

    /** ② 空书 total=0 不抛：纸带、映射、刻度、统计全链路兜底，不除零不越界。 */
    @Test
    fun `empty book reports zero without throwing`() {
        val tape = BookTape.of(emptyList())
        assertEquals(0, tape.totalLines)
        assertEquals(0, tape.chapterCount)
        assertEquals(0, tape.startLine(0))
        assertEquals(0, tape.endLine(0))
        assertEquals(null, tape.interval(0))

        val point = ProgressMapping.ofLine(tape, 0)
        assertEquals(0, point.globalLine)
        assertEquals(0, point.chapterIndex)
        assertEquals(0, point.lineInChapter)
        assertEquals(0.0, point.ratio, 1e-9)
        assertEquals(0, ProgressMapping.toLine(tape, 0.5))
        assertEquals(null, ProgressMapping.chapterAt(tape, 0))
        assertEquals(0, ProgressMapping.jumpByPage(tape, 1, 5))

        val ticks = Ticks.of(tape, 20)
        assertTrue(ticks.regular.isEmpty())
        assertTrue(ticks.chapterBoundaries.isEmpty())

        val stats = ProgressStats.of(tape, 20)
        assertEquals(0, stats.totalLines)
        assertEquals(0, stats.chapterCount)
        assertEquals(0, stats.shortestChapterLines)
        assertEquals(0, stats.longestChapterLines)
        assertEquals(20, stats.tickCount)
    }

    /** ⑨ 刻度数多于总行数时退化为逐行：常规刻度恰为每行一刻，顺序齐全。 */
    @Test
    fun `more ticks than lines degrade to per line`() {
        val tape = fixture()

        val plenty = Ticks.of(tape, 100)
        assertEquals((0 until 10).toList(), plenty.regular)

        // 等于总行数同样走逐行退化。
        val equal = Ticks.of(tape, 10)
        assertEquals((0 until 10).toList(), equal.regular)
    }

    /** ⑩ 章界刻度与章数一致：每章首行单列，条数等于章数，位置回源区间左端。 */
    @Test
    fun `chapter boundary ticks match chapter count`() {
        val tape = fixture()
        val ticks = Ticks.of(tape, 4)

        assertEquals(tape.chapterCount, ticks.chapterBoundaries.size)
        assertEquals(listOf(0, 3, 8), ticks.chapterBoundaries)
    }

    /** ⑪ 最短最长章统计正确：极值回源各章行数；总量与章数对账一致。 */
    @Test
    fun `shortest and longest chapter stats are correct`() {
        val tape = fixture()
        val stats = ProgressStats.of(tape, 12)

        assertEquals(10, stats.totalLines)
        assertEquals(3, stats.chapterCount)
        assertEquals(2, stats.shortestChapterLines)
        assertEquals(5, stats.longestChapterLines)
        assertEquals(12, stats.tickCount)
    }
}
