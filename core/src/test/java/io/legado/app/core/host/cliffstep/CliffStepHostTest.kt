package io.legado.app.core.host.cliffstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cliffstep 单测：覆盖五阶划分、边界等值归属、空态兜底与总量守恒。
 */
class CliffStepHostTest {

    private val host = CliffStepHost()

    private fun grid(rows: Int, cols: Int, data: List<List<Double>>) = StepGrid(rows, cols, data)

    @Test
    fun fiveLevels_codesOrdered() {
        assertEquals(0, StepLevel.VALLEY.code)
        assertEquals(4, StepLevel.CLIFF.code)
        assertEquals(5, StepLevel.entries.size)
    }

    @Test
    fun lowestCell_fallsToValley() {
        val g = grid(1, 5, listOf(listOf(0.0, 20.0, 40.0, 60.0, 80.0)))
        val s = host.compute(g)
        assertEquals(1, s.countOf(StepLevel.VALLEY))
    }

    @Test
    fun highestCell_fallsToCliff() {
        val g = grid(1, 5, listOf(listOf(0.0, 20.0, 40.0, 60.0, 80.0)))
        val s = host.compute(g)
        assertEquals(1, s.countOf(StepLevel.CLIFF))
    }

    @Test
    fun maxCell_fallsToCliffUnderRelativeBands() {
        // 主源按批次 min-max 相对分档：本例 min=0、max=20，最高值 20 命中 :141 特判直归崖阶；
        // 最低值 0 归谷阶，不存在固定 0–100、步长 20 的绝对分档。
        val g = grid(1, 2, listOf(listOf(0.0, 20.0)))
        val s = host.compute(g)
        assertEquals(1, s.countOf(StepLevel.VALLEY))
        assertEquals(1, s.countOf(StepLevel.CLIFF))
    }

    @Test
    fun boundaries_areMonotonic() {
        val g = grid(2, 3, listOf(listOf(0.0, 30.0, 60.0), listOf(10.0, 40.0, 90.0)))
        val s = host.compute(g)
        for (i in 1 until s.bands.size) {
            assertTrue(s.bands[i].lowerM >= s.bands[i - 1].upperM - 1e-9)
        }
    }

    @Test
    fun histogramTotal_equalsValidCount() {
        val g = grid(3, 3, listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(4.0, 5.0, 6.0),
            listOf(7.0, 8.0, 9.0)
        ))
        val s = host.compute(g)
        assertEquals(s.validCount, s.histogramTotal)
    }

    @Test
    fun allNan_reportsAllNan() {
        val g = grid(2, 2, List(2) { List(2) { Double.NaN } })
        val s = host.compute(g)
        assertEquals(StepError.ALL_NAN, s.error)
        assertFalse(s.isUsable)
    }

    @Test
    fun flatGrid_allFallToGentle() {
        val g = grid(2, 2, List(2) { List(2) { 12.0 } })
        val s = host.compute(g)
        assertEquals(4, s.countOf(StepLevel.GENTLE))
        assertEquals(0, s.countOf(StepLevel.CLIFF))
    }

    @Test
    fun singleCell_assignedDeterministically() {
        val s = host.compute(grid(1, 1, listOf(listOf(5.0))))
        assertTrue(s.countOf(StepLevel.GENTLE) + s.countOf(StepLevel.VALLEY) >= 1)
    }

    @Test
    fun raggedRows_reportsBadDims() {
        val g = grid(2, 2, listOf(listOf(1.0, 2.0), listOf(3.0)))
        val s = host.compute(g)
        assertEquals(StepError.BAD_DIMS, s.error)
    }

    @Test
    fun computeTwice_isIdempotent() {
        val g = grid(2, 2, listOf(listOf(0.0, 40.0), listOf(60.0, 100.0)))
        val first = host.compute(g)
        val second = host.compute(g)
        assertEquals(first.histogramTotal, second.histogramTotal)
        assertEquals(first.countOf(StepLevel.CLIFF), second.countOf(StepLevel.CLIFF))
    }

    @Test
    fun nanCells_notCountedInHistogram() {
        val g = grid(1, 3, listOf(listOf(1.0, Double.NaN, 3.0)))
        val s = host.compute(g)
        assertEquals(2, s.validCount)
        assertEquals(2, s.histogramTotal)
    }

    @Test
    fun levelLabels_nonEmpty() {
        StepLevel.entries.forEach { assertTrue(it.label.isNotEmpty()) }
    }

    @Test
    fun ramp_separatesGentleAndSteep() {
        val g = grid(1, 5, listOf(listOf(0.0, 20.0, 40.0, 60.0, 80.0)))
        val s = host.compute(g)
        assertEquals(1, s.countOf(StepLevel.GENTLE))
        assertEquals(1, s.countOf(StepLevel.STEEP))
    }

    @Test
    fun errorSnapshot_histogramNonNull() {
        val s = host.compute(grid(0, 0, emptyList()))
        assertEquals(0, s.histogramTotal)
        assertTrue(s.ruleNote.isNotEmpty())
    }

    // 手算：widthRatioOf 先判非有限/零量程回 0.0，不把 NaN/Inf 放进 coerceIn
    // （coerceIn 对 NaN 恒不成立，会原样透传）；正常有限量程 10.0/20.0=0.5。
    @Test
    fun widthRatioOf_nonFiniteOrZeroRange_returnsZero() {
        val band = StepBand(StepLevel.VALLEY, 0.0, 10.0)
        assertEquals(0.0, band.widthRatioOf(Double.NaN), 1e-9)
        assertEquals(0.0, band.widthRatioOf(Double.POSITIVE_INFINITY), 1e-9)
        assertEquals(0.0, band.widthRatioOf(0.0), 1e-9)
        assertEquals(0.5, band.widthRatioOf(20.0), 1e-9)
    }
}
