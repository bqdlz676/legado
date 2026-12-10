package io.legado.app.core.host.ravineweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ravineweight 单测：覆盖峰体识别、双权重归一、TopK 截断、空态兜底与排名稳定性。
 */
class RavineWeightHostTest {

    private val host = RavineWeightHost()

    private fun grid(rows: Int, cols: Int, data: List<List<Double>>) = WeightGrid(rows, cols, data)

    private fun twoPeakGrid(): WeightGrid = grid(5, 5, listOf(
        listOf(1.0, 1.0, 1.0, 1.0, 1.0),
        listOf(1.0, 5.0, 1.0, 1.0, 1.0),
        listOf(1.0, 1.0, 1.0, 1.0, 1.0),
        listOf(1.0, 1.0, 1.0, 9.0, 1.0),
        listOf(1.0, 1.0, 1.0, 1.0, 1.0)
    ))

    @Test
    fun twoPeaks_detectedBoth() {
        val s = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 5)
        assertEquals(WeightError.OK, s.error)
        assertEquals(2, s.peakCount)
    }

    @Test
    fun balancedScores_inRange() {
        val s = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 5)
        assertTrue(s.scoresInRange)
        assertTrue(s.isUsable)
    }

    @Test
    fun volumeFirstScheme_recorded() {
        val s = host.compute(twoPeakGrid(), WeightScheme.VOLUME_FIRST, 5)
        assertEquals(WeightScheme.VOLUME_FIRST, s.scheme)
        assertEquals("体积优先", s.scheme.label)
    }

    @Test
    fun allSchemes_weightsValid() {
        WeightScheme.entries.forEach { assertTrue(it.weightsValid) }
    }

    @Test
    fun topK_cappedToListSize() {
        val s = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 10)
        assertEquals(2, s.topK.size)
    }

    @Test
    fun singlePeak_bothDimensionsNormalizedToOne() {
        val g = grid(3, 3, listOf(
            listOf(1.0, 1.0, 1.0),
            listOf(1.0, 4.0, 1.0),
            listOf(1.0, 1.0, 1.0)
        ))
        val s = host.compute(g, WeightScheme.BALANCED, 3)
        assertEquals(1, s.peakCount)
        assertEquals(1.0, s.ranked[0].volumeScore, 1e-9)
        assertEquals(1.0, s.ranked[0].slopeScore, 1e-9)
    }

    @Test
    fun flatGrid_reportsNoPeak() {
        val g = grid(3, 3, List(3) { List(3) { 3.0 } })
        val s = host.compute(g)
        assertEquals(WeightError.NO_PEAK, s.error)
        assertTrue(s.ranked.isEmpty())
    }

    @Test
    fun computeTwice_isIdempotent() {
        val first = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 5)
        val second = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 5)
        assertEquals(first.topKIds, second.topKIds)
        assertEquals(first.ranked.size, second.ranked.size)
    }

    @Test
    fun schemeSwitch_keepsNormalizedParts() {
        val a = host.compute(twoPeakGrid(), WeightScheme.VOLUME_FIRST, 5)
        val b = host.compute(twoPeakGrid(), WeightScheme.SLOPE_FIRST, 5)
        assertEquals(a.ranked[0].volumeScore, b.ranked[0].volumeScore, 1e-9)
        assertEquals(a.ranked[0].slopeScore, b.ranked[0].slopeScore, 1e-9)
    }

    @Test
    fun nanNeighbors_skippedWithoutCrash() {
        val g = grid(3, 3, listOf(
            listOf(Double.NaN, 2.0, Double.NaN),
            listOf(2.0, 6.0, 2.0),
            listOf(Double.NaN, 2.0, Double.NaN)
        ))
        val s = host.compute(g)
        assertEquals(WeightError.OK, s.error)
        assertEquals(1, s.peakCount)
    }

    // 中心 +Inf 高程不被当成局部高峰；Inf 点按缺测跳过，不得进峰体识别与归一基准。
    @Test
    fun infiniteCenter_notDetectedAsPeak() {
        val g = grid(3, 3, listOf(
            listOf(2.0, 2.0, 2.0),
            listOf(2.0, Double.POSITIVE_INFINITY, 2.0),
            listOf(2.0, 2.0, 2.0)
        ))
        val s = host.compute(g)
        assertEquals(WeightError.NO_PEAK, s.error)
        assertEquals(0, s.peakCount)
    }

    @Test
    fun tieOrder_stableByIdAscending() {
        val g = grid(3, 5, listOf(
            listOf(1.0, 1.0, 1.0, 1.0, 1.0),
            listOf(1.0, 5.0, 1.0, 5.0, 1.0),
            listOf(1.0, 1.0, 1.0, 1.0, 1.0)
        ))
        val s = host.compute(g)
        assertTrue(s.rankingSorted)
        assertEquals(0, s.ranked[0].bodyId)
    }

    @Test
    fun emptyGrid_reportsEmpty() {
        val s = host.compute(grid(0, 0, emptyList()))
        assertEquals(WeightError.EMPTY_GRID, s.error)
    }

    @Test
    fun raggedRows_reportsBadDims() {
        val g = grid(2, 2, listOf(listOf(1.0, 2.0), listOf(3.0)))
        assertEquals(WeightError.BAD_DIMS, host.compute(g).error)
    }

    @Test
    fun allNan_reportsAllNan() {
        val g = grid(2, 2, List(2) { List(2) { Double.NaN } })
        assertEquals(WeightError.ALL_NAN, host.compute(g).error)
    }

    @Test
    fun topKIds_matchRankedOrder() {
        val s = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 1)
        assertEquals(s.ranked.first().bodyId, s.topKIds.first())
    }

    @Test
    fun volumeShare_inUnitRange() {
        val s = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 5)
        s.ranked.forEach { assertTrue(it.volumeShare in 0.0..1.001) }
    }

    @Test
    fun `grid invariants and peak neighbors`() {
        val g = twoPeakGrid()
        assertTrue(g.isValidDims)
        assertEquals(25, g.validCount)
        assertEquals(0, g.nanCount)
        assertEquals(25, g.cellCount)
        assertEquals(5.0, g.at(1, 1), 1e-9)
        assertTrue(g.at(9, 9).isNaN())
        assertEquals(25, g.validSequence().size)

        val s = host.compute(g, WeightScheme.BALANCED, 5)
        assertTrue(s.bodies.all { it.hasNeighbors })
    }

    @Test
    fun `stats conservation extrema`() {
        val s = host.compute(twoPeakGrid(), WeightScheme.BALANCED, 5)
        assertTrue(s.decompositionConserved)
        assertTrue(s.volumeMax > 0.0)
        assertTrue(s.slopeMax > 0.0)
        assertEquals(s.ranked.last().totalScore, s.topKThreshold, 1e-9)
        assertEquals(2, s.tieGroupCount)
        assertTrue(s.averageTotal > 0.0)
        assertEquals(WeightState.DONE, host.state)
    }
}
