package io.legado.app.core.host.doumark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标注渲染契约：位置不漂移、越界丢弃、密度计算、撤销。
 */
class DoumarkHostTest {

    private val host = DoumarkHost()

    @Test
    fun marksAreInsertedInPlace() {
        val r = host.apply(DoumarkInput("甲乙丙", listOf(1, 2))) as DoumarkResult.Ready
        assertEquals("甲，乙，丙", r.markedText)
        assertEquals(2, r.inserted)
    }

    @Test
    fun unsortedMarksStillRenderInOrder() {
        val r = host.apply(DoumarkInput("甲乙丙", listOf(2, 1))) as DoumarkResult.Ready
        assertEquals("甲，乙，丙", r.markedText)
    }

    @Test
    fun markAtZeroInsertsAtHead() {
        val r = host.apply(DoumarkInput("甲乙", listOf(0))) as DoumarkResult.Ready
        assertEquals("，甲乙", r.markedText)
    }

    @Test
    fun markAtEndAppendsTail() {
        val r = host.apply(DoumarkInput("甲乙", listOf(2))) as DoumarkResult.Ready
        assertEquals("甲乙，", r.markedText)
    }

    @Test
    fun periodMarkIsSupported() {
        val r = host.apply(DoumarkInput("甲乙", listOf(1)), DoumarkHost.MARK_PERIOD) as DoumarkResult.Ready
        assertEquals("甲。乙", r.markedText)
    }

    @Test
    fun outOfRangeMarkIsDropped() {
        val r = host.apply(DoumarkInput("甲乙丙", listOf(1, 9))) as DoumarkResult.Degraded
        assertEquals("甲，乙丙", r.markedText)
        assertEquals(1, r.dropped)
    }

    @Test
    fun negativeMarkIsDropped() {
        val r = host.apply(DoumarkInput("甲乙", listOf(-1))) as DoumarkResult.Degraded
        assertEquals(1, r.dropped)
        assertEquals("甲乙", r.markedText)
    }

    @Test
    fun emptyTextFails() {
        val r = host.apply(DoumarkInput("", listOf(0)))
        assertTrue(r is DoumarkResult.Failed)
        assertEquals(1, (r as DoumarkResult.Failed).code)
    }

    @Test
    fun noMarkGivesEmptyState() {
        val r = host.apply(DoumarkInput("甲乙", emptyList()))
        assertTrue(r is DoumarkResult.Empty)
    }

    @Test
    fun removeDeletesOnlyTargetPosition() {
        assertEquals(listOf(1, 3), host.remove(listOf(1, 2, 3), 2))
        assertEquals(listOf(1, 2), host.remove(listOf(1, 2), 9))
    }

    @Test
    fun densityIsThousandths() {
        assertEquals(666, host.density(2, 3))
        assertEquals(0, host.density(0, 0))
        assertEquals(1000, host.density(5, 5))
    }

    @Test
    fun predictLengthCountsValidMarks() {
        assertEquals(5, host.predictLength(3, listOf(1, 2)))
        assertEquals(4, host.predictLength(3, listOf(1, 99)))
        assertEquals(0, host.predictLength(-1, listOf(1)))
    }

    @Test
    fun crowdedPositionsFindsTooCloseMarks() {
        assertEquals(listOf(3), host.crowdedPositions(listOf(1, 3, 10), 3))
        assertTrue(host.crowdedPositions(listOf(1), 3).isEmpty())
    }

    @Test
    fun statsTrackInsertAndDrop() {
        val s = DoumarkStats.merge(
            DoumarkStats.of(host.apply(DoumarkInput("甲乙", listOf(1)))),
            DoumarkStats.of(host.apply(DoumarkInput("甲乙", listOf(9))))
        )
        assertEquals(1, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.droppedTotal)
        assertEquals(500, s.dropRate)
    }

    // 对账 · 最大标注位置回查；无标注回 -1 而不是缺省值。
    @Test
    fun `maxPos returns largest or minus one`() {
        assertEquals(5, host.maxPos(listOf(3, 1, 5)))
        assertEquals(-1, host.maxPos(emptyList()))
    }

    // 对账 · 无标注与空原文分别进 empty/failed 计数。
    @Test
    fun `stats empty and failed counts`() {
        val empty = DoumarkStats.of(host.apply(DoumarkInput("甲乙", emptyList())))
        val failed = DoumarkStats.of(host.apply(DoumarkInput("", listOf(0))))
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
    }
}
