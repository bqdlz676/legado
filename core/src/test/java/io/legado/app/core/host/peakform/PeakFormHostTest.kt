package io.legado.app.core.host.peakform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * peakform 单测：覆盖正常采样、维度边界、缺测越界、幂等与空态兜底。
 * 断言只依赖本包 Model/Host/Stats，不触碰平台与 IO。
 */
class PeakFormHostTest {

    private val host = PeakFormHost()

    private fun grid(rows: Int, cols: Int, data: List<List<Double>>) = FormGrid(rows, cols, data)

    @Test
    fun validGrid_returnsOk() {
        val g = grid(2, 2, listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)))
        val s = host.compute(g)
        assertEquals(FormError.OK, s.error)
        assertTrue(s.isUsable)
    }

    @Test
    fun emptyGrid_reportsEmpty() {
        val g = grid(0, 0, emptyList())
        val s = host.compute(g)
        assertEquals(FormError.EMPTY_GRID, s.error)
        assertFalse(s.isUsable)
    }

    @Test
    fun raggedRows_reportsBadDims() {
        val g = grid(2, 2, listOf(listOf(1.0, 2.0), listOf(3.0)))
        val s = host.compute(g)
        assertEquals(FormError.BAD_DIMS, s.error)
    }

    @Test
    fun allNaN_reportsAllNan() {
        val g = grid(1, 2, listOf(listOf(Double.NaN, Double.NaN)))
        val s = host.compute(g)
        assertEquals(FormError.ALL_NAN, s.error)
    }

    @Test
    fun singleCell_doesNotCrash() {
        val g = grid(1, 1, listOf(listOf(3.0)))
        val s = host.compute(g)
        assertEquals(FormError.OK, s.error)
        assertEquals(0.0, s.meanSlope, 1e-9)
        assertEquals(0.0, s.reliefM, 1e-9)
    }

    @Test
    fun pyramid_detectsSingleRidge() {
        val g = grid(3, 3, listOf(
            listOf(1.0, 1.0, 1.0),
            listOf(1.0, 5.0, 1.0),
            listOf(1.0, 1.0, 1.0)
        ))
        val s = host.compute(g)
        assertEquals(1, s.ridgeCellCount)
    }

    @Test
    fun ramp_maxSlopeIsKnown() {
        val g = grid(1, 3, listOf(listOf(0.0, 2.0, 4.0)))
        val s = host.compute(g)
        assertEquals(2.0, s.maxSlope, 1e-9)
        assertEquals(2.0, s.meanSlope, 1e-9)
    }

    @Test
    fun flatGrid_hasNoRidge() {
        val g = grid(3, 3, List(3) { List(3) { 7.0 } })
        val s = host.compute(g)
        assertEquals(0, s.ridgeCellCount)
        assertEquals(0.0, s.reliefM, 1e-9)
    }

    @Test
    fun reliefEqualsMinusMin() {
        val g = grid(2, 2, listOf(listOf(2.0, 8.0), listOf(4.0, 6.0)))
        val s = host.compute(g)
        assertEquals(2.0, s.minM, 1e-9)
        assertEquals(8.0, s.maxM, 1e-9)
        assertEquals(6.0, s.reliefM, 1e-9)
    }

    @Test
    fun outOfRangeCoordinate_returnsNaN() {
        val g = grid(2, 2, listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)))
        assertTrue(g.at(9, 9).isNaN())
        assertTrue(g.at(-1, 0).isNaN())
    }

    @Test
    fun computeTwice_isIdempotent() {
        val g = grid(2, 3, listOf(listOf(1.0, 3.0, 5.0), listOf(2.0, 4.0, 6.0)))
        val first = host.compute(g)
        val second = host.compute(g)
        assertEquals(first.maxSlope, second.maxSlope, 1e-9)
        assertEquals(first.reliefM, second.reliefM, 1e-9)
        assertEquals(first.ridgeCellCount, second.ridgeCellCount)
    }

    @Test
    fun errorSnapshot_fieldsNonNullAndFinite() {
        val s = host.compute(grid(0, 0, emptyList()))
        assertTrue(s.slopesFinite)
        assertTrue(s.reliefNonNegative)
        assertEquals(0, s.validCellCount)
    }

    @Test
    fun nanCellSkippedInValidCount() {
        val g = grid(1, 3, listOf(listOf(1.0, Double.NaN, 3.0)))
        val s = host.compute(g)
        assertEquals(2, s.validCellCount)
    }

    // +Inf 高程按缺测剔除：不计入有效点，也不进山脊识别与极值/隆起量统计。
    @Test
    fun infiniteCellSkippedInValidCount() {
        val g = grid(1, 3, listOf(listOf(1.0, Double.POSITIVE_INFINITY, 3.0)))
        val s = host.compute(g)
        assertEquals(2, s.validCellCount)
        assertTrue(s.minM.isFinite())
        assertTrue(s.maxM.isFinite())
    }

    @Test
    fun aspectFoldedIntoHalfCircle() {
        val g = grid(3, 3, listOf(
            listOf(0.0, 0.0, 0.0),
            listOf(1.0, 5.0, 1.0),
            listOf(0.0, 0.0, 0.0)
        ))
        val s = host.compute(g)
        assertTrue(s.dominantAspectDeg >= 0.0)
        assertTrue(s.dominantAspectDeg < 180.0)
    }

    @Test
    fun deepBelowThreshold_reportsOutOfRange() {
        val g = grid(1, 1, listOf(listOf(-12000.0)))
        val s = host.compute(g)
        assertEquals(FormError.OUT_OF_RANGE, s.error)
    }
}
