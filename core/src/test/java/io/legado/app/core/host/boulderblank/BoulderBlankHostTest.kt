package io.legado.app.core.host.boulderblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * boulderblank 单测：覆盖六种退化输入分类、优先级、阈值边界与非空兜底。
 */
class BoulderBlankHostTest {

    private val host = BoulderBlankHost()

    private fun grid(rows: Int, cols: Int, data: List<List<Double>>) = BlankGrid(rows, cols, data)

    @Test
    fun emptyGrid_classifiedEmpty() {
        val s = host.inspect(grid(0, 0, emptyList()))
        assertEquals(BlankKind.EMPTY, s.kind)
        assertTrue(s.isDegenerate)
    }

    @Test
    fun singleCell_classifiedSingle() {
        val s = host.inspect(grid(1, 1, listOf(listOf(3.0))))
        assertEquals(BlankKind.SINGLE, s.kind)
        assertEquals(1, s.validCount)
    }

    @Test
    fun flatGrid_classifiedFlat() {
        val g = grid(2, 2, List(2) { List(2) { 12.0 } })
        val s = host.inspect(g)
        assertEquals(BlankKind.FLAT, s.kind)
        assertEquals(0.0, s.meanSlope, 1e-9)
    }

    @Test
    fun allNan_classifiedAllNan() {
        val g = grid(2, 2, List(2) { List(2) { Double.NaN } })
        val s = host.inspect(g)
        assertEquals(BlankKind.ALL_NAN, s.kind)
        assertEquals(0, s.validCount)
    }

    @Test
    fun extremeHigh_classifiedExtremeHigh() {
        val g = grid(1, 2, listOf(listOf(100.0, 8848.0)))
        val s = host.inspect(g)
        assertEquals(BlankKind.EXTREME_HIGH, s.kind)
    }

    @Test
    fun extremeLowSlope_classifiedLowSlope() {
        // 高差 0.0005 米，平均坡度低于 0.001 阈值，判极缓。
        val g = grid(1, 2, listOf(listOf(0.0, 0.0005)))
        val s = host.inspect(g)
        assertEquals(BlankKind.EXTREME_LOW_SLOPE, s.kind)
    }

    @Test
    fun normalRamp_classifiedNormal() {
        val g = grid(1, 3, listOf(listOf(0.0, 10.0, 20.0)))
        val s = host.inspect(g)
        assertEquals(BlankKind.NORMAL, s.kind)
        assertFalse(s.isDegenerate)
    }

    @Test
    fun reportFields_neverNullAndFinite() {
        val s = host.inspect(grid(0, 0, emptyList()))
        assertTrue(s.note.isNotEmpty())
        assertTrue(s.minM.isFinite())
        assertTrue(s.maxM.isFinite())
        assertTrue(s.meanSlope.isFinite())
        assertTrue(s.rangeConsistent)
    }

    @Test
    fun raggedRows_classifiedEmpty() {
        val g = grid(2, 2, listOf(listOf(1.0, 2.0), listOf(3.0)))
        val s = host.inspect(g)
        assertEquals(BlankKind.EMPTY, s.kind)
    }

    @Test
    fun inspectTwice_isIdempotent() {
        val g = grid(2, 2, listOf(listOf(0.0, 10.0), listOf(20.0, 30.0)))
        val first = host.inspect(g)
        val second = host.inspect(g)
        assertEquals(first.kind, second.kind)
        assertEquals(first.validCount, second.validCount)
    }

    @Test
    fun mixedNan_validCountReflectsValidOnly() {
        val g = grid(1, 3, listOf(listOf(1.0, Double.NaN, 3.0)))
        val s = host.inspect(g)
        assertEquals(2, s.validCount)
        assertEquals(3, s.cellCount)
    }

    @Test
    fun emptyExtremes_defaultToZero() {
        val s = host.inspect(grid(0, 0, emptyList()))
        assertEquals(0.0, s.minM, 1e-9)
        assertEquals(0.0, s.maxM, 1e-9)
    }

    @Test
    fun belowHighThreshold_staysNormal() {
        val g = grid(1, 2, listOf(listOf(7998.0, 7999.0)))
        val s = host.inspect(g)
        assertFalse(s.kind == BlankKind.EXTREME_HIGH)
    }

    @Test
    fun maxAtHighThreshold_staysNormal() {
        // 极高判定为 `max > 8000.0` 严格高于；最高高程恰为 8000.0 不判极高。
        // 手算：网格 [7999.0, 8000.0]，min=7999.0、max=8000.0，非全平；
        // 坡度样本仅右侧一对 |8000.0-7999.0|=1.0，均值 1.0 ≥ 0.001 不判极缓，落正常。
        val g = grid(1, 2, listOf(listOf(7999.0, 8000.0)))
        val s = host.inspect(g)
        assertEquals(BlankKind.NORMAL, s.kind)
    }

    @Test
    fun slopeAtThreshold_isNotLowSlope() {
        // 坡度恰为 0.001，规则为“低于”阈值才判极缓，边界归入正常。
        val g = grid(1, 2, listOf(listOf(0.0, 0.001)))
        val s = host.inspect(g)
        assertFalse(s.kind == BlankKind.EXTREME_LOW_SLOPE)
    }

    @Test
    fun justAboveHighThreshold_classifiedExtremeHigh() {
        // 紧邻极高上界外第一值：8000.01 > 8000.0，越过严格高于阈值，判极高；非全平、坡度非极缓。
        val g = grid(1, 2, listOf(listOf(0.0, 8000.01)))
        val s = host.inspect(g)
        assertEquals(BlankKind.EXTREME_HIGH, s.kind)
    }

    @Test
    fun justBelowLowSlopeThreshold_classifiedLowSlope() {
        // 紧邻极缓下界外第一值：0.0009 < 0.001，低于严格低于阈值，判极缓。
        val g = grid(1, 2, listOf(listOf(0.0, 0.0009)))
        val s = host.inspect(g)
        assertEquals(BlankKind.EXTREME_LOW_SLOPE, s.kind)
    }

    @Test
    fun flatHighPlateau_priorityFlatOverHigh() {
        val g = grid(2, 2, List(2) { List(2) { 9000.0 } })
        val s = host.inspect(g)
        assertEquals(BlankKind.FLAT, s.kind)
    }

    @Test
    fun normalRamp_minMaxMatch() {
        val g = grid(2, 2, listOf(listOf(2.0, 8.0), listOf(4.0, 6.0)))
        val s = host.inspect(g)
        assertEquals(2.0, s.minM, 1e-9)
        assertEquals(8.0, s.maxM, 1e-9)
    }
}
