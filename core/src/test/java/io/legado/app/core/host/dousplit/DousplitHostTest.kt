package io.legado.app.core.host.dousplit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 再切分契约：优先标点、无标点硬切、上限与空态分支。
 */
class DousplitHostTest {

    private val host = DousplitHost()

    @Test
    fun pauseInsideWindowIsUsed() {
        val r = host.split(DousplitInput("甲乙丙丁，戊己庚辛", 6)) as DousplitResult.Ready
        assertEquals(2, r.segments.size)
        assertEquals(5, r.segments[0].end)
        assertEquals("戊己庚辛", r.segments[1].text)
        assertEquals(1, r.commaCount)
    }

    @Test
    fun segmentOffsetsAreContiguous() {
        val r = host.split(DousplitInput("甲乙丙丁，戊己庚辛", 6)) as DousplitResult.Ready
        assertEquals(0, r.segments[0].start)
        assertEquals(r.segments[0].end, r.segments[1].start)
    }

    @Test
    fun noPauseFallsBackToHardCut() {
        val r = host.split(DousplitInput("甲乙丙丁戊己庚辛", 4))
        assertTrue(r is DousplitResult.Degraded)
        assertEquals("dou.split.hard_cut", (r as DousplitResult.Degraded).reasonKey)
        assertEquals(2, r.segments.size)
    }

    @Test
    fun hardCutCoversAllCharacters() {
        val r = host.split(DousplitInput("甲乙丙丁戊己庚辛", 4)) as DousplitResult.Degraded
        assertEquals(8, r.segments[0].end + (r.segments[1].end - r.segments[1].start))
    }

    @Test
    fun shortSentenceStaysWhole() {
        val r = host.split(DousplitInput("甲乙。", 10)) as DousplitResult.Ready
        assertEquals(1, r.segments.size)
        assertEquals(3, r.segments[0].end)
    }

    @Test
    fun zeroLimitFails() {
        val r = host.split(DousplitInput("甲乙", 0))
        assertTrue(r is DousplitResult.Failed)
        assertEquals(1, (r as DousplitResult.Failed).code)
    }

    @Test
    fun limitAboveCeilingFails() {
        val r = host.split(DousplitInput("甲乙", DousplitHost.MAX_LIMIT + 1))
        assertTrue(r is DousplitResult.Failed)
        assertEquals(2, (r as DousplitResult.Failed).code)
    }

    @Test
    fun emptySentenceGivesEmptyState() {
        assertTrue(host.split(DousplitInput("", 5)) is DousplitResult.Empty)
    }

    @Test
    fun countReflectsSegments() {
        assertEquals(2, host.count(host.split(DousplitInput("甲乙丙丁，戊己庚辛", 6))))
        assertEquals(0, host.count(host.split(DousplitInput("", 5))))
    }

    @Test
    fun longestIndexPointsToLongestSegment() {
        val r = host.split(DousplitInput("甲乙，丙丁戊己庚辛", 6)) as DousplitResult.Ready
        assertEquals(1, r.longestIndex)
    }

    @Test
    fun statsHardCutRateComputed() {
        val hard = DousplitStats.of(host.split(DousplitInput("甲乙丙丁戊己", 3)))
        assertEquals(1, hard.degradedCount)
        assertEquals(1000, hard.hardCutRate)
    }

    @Test
    fun rebalanceMergesTinyTail() {
        val segs = listOf(
            DousplitSegment(0, 5, "甲乙丙丁，"),
            DousplitSegment(5, 6, "戊")
        )
        val out = host.rebalance(segs, 3)
        assertEquals(1, out.size)
        assertEquals(6, out[0].end)
        assertEquals(0, out[0].start)
    }

    @Test
    fun avgLengthDividesBySegments() {
        val segs = listOf(DousplitSegment(0, 4, "甲乙丙丁"), DousplitSegment(4, 8, "戊己庚辛"))
        assertEquals(4, host.avgLength(segs))
        assertEquals(0, host.avgLength(emptyList()))
    }

    @Test
    fun stateNameFixedPerBranch() {
        assertEquals("Ready", DousplitStats.stateOf(host.split(DousplitInput("甲乙。", 10))))
        assertEquals("Empty", DousplitStats.stateOf(host.split(DousplitInput("", 5))))
    }

    // 对账 · 负上限同样判非法，非法结果段数回 0。
    @Test
    fun `negative limit fails and count zero`() {
        val r = host.split(DousplitInput("甲乙", -3))
        assertTrue(r is DousplitResult.Failed)
        assertEquals(1, (r as DousplitResult.Failed).code)
        assertEquals(0, host.count(r))
    }

    // 对账 · 标点切出的就绪件登记片段总数与停顿命中数。
    @Test
    fun `stats ready segment and comma totals`() {
        val s = DousplitStats.of(host.split(DousplitInput("甲乙丙丁，戊己庚辛", 6)))
        assertEquals(1, s.readyCount)
        assertEquals(2, s.segmentTotal)
        assertEquals(1, s.commaTotal)
    }
}
