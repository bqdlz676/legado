package io.legado.app.core.host.tiecord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 系绳兜底纯 JVM 单测：六种坏输入各收口确定对象，断言类别、钳值与回收归因。
 * 覆盖空囊形、零孔隙率、负香料重、全 NaN、极巨、极微、幂等与统计计数。
 */
class TiecordHostTest {

    private fun host() = TiecordHost()

    @Test
    fun `empty shape with zero length falls back`() {
        val r = host().resolveBlank(0.0, 60.0, 0.5, 10.0)
        assertEquals(BlankKind.EMPTY_SHAPE, r.kind)
        assertEquals(BlankReason.FALLBACK, r.reason)
        assertFalse(r.recovered)
    }

    @Test
    fun `empty shape with zero width falls back`() {
        val r = host().resolveBlank(100.0, 0.0, 0.5, 10.0)
        assertEquals(BlankKind.EMPTY_SHAPE, r.kind)
    }

    @Test
    fun `zero porosity keeps dimensions and lifts porosity to default`() {
        val r = host().resolveBlank(100.0, 60.0, 0.0, 10.0)
        assertEquals(BlankKind.ZERO_POROSITY, r.kind)
        assertTrue(r.recovered)
        assertEquals(0.5, r.fallbackPorosity, 1e-9)
    }

    @Test
    fun `negative weight falls back to default sachet`() {
        val r = host().resolveBlank(100.0, 60.0, 0.5, -4.0)
        assertEquals(BlankKind.NEGATIVE_WEIGHT, r.kind)
        assertFalse(r.recovered)
        assertEquals(TiecordBounds.DEFAULT_WEIGHT_G, r.fallbackWeightG, 1e-9)
    }

    @Test
    fun `all nan inputs resolve to all nan kind`() {
        val r = host().resolveBlank(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertFalse(r.recovered)
    }

    @Test
    fun `single nan parameter falls back to defaults without leaking nan into snapshot`() {
        val r = host().resolveBlank(Double.NaN, 60.0, 0.5, 10.0)
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankReason.FALLBACK, r.reason)
        assertFalse(r.recovered)
        assertFalse(r.fallbackLengthMm.isNaN())
        assertFalse(r.fallbackWidthMm.isNaN())
        assertFalse(r.fallbackPorosity.isNaN())
        assertFalse(r.fallbackWeightG.isNaN())
        assertEquals(TiecordBounds.DEFAULT_LENGTH_MM, r.fallbackLengthMm, 1e-9)
        assertEquals(TiecordBounds.DEFAULT_WIDTH_MM, r.fallbackWidthMm, 1e-9)
        assertEquals(TiecordBounds.DEFAULT_POROSITY, r.fallbackPorosity, 1e-9)
        assertEquals(TiecordBounds.DEFAULT_WEIGHT_G, r.fallbackWeightG, 1e-9)
    }

    @Test
    fun `single infinite parameter falls back to defaults`() {
        val r = host().resolveBlank(Double.POSITIVE_INFINITY, 60.0, 0.5, 10.0)
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertFalse(r.recovered)
        assertFalse(r.fallbackLengthMm.isInfinite())
        assertFalse(r.fallbackLengthMm.isNaN())
    }

    @Test
    fun `oversize length clamps to upper bound`() {
        val r = host().resolveBlank(1000.0, 60.0, 0.5, 10.0)
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertTrue(r.recovered)
        assertEquals(500.0, r.fallbackLengthMm, 1e-9)
    }

    @Test
    fun `oversize weight clamps to upper bound`() {
        val r = host().resolveBlank(100.0, 60.0, 0.5, 999.0)
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(500.0, r.fallbackWeightG, 1e-9)
    }

    @Test
    fun `oversize porosity clamps to upper bound`() {
        val r = host().resolveBlank(100.0, 60.0, 1.5, 10.0)
        assertEquals(BlankKind.OVERSIZE, r.kind)
        assertEquals(1.0, r.fallbackPorosity, 1e-9)
    }

    @Test
    fun `undersize length clamps to lower bound`() {
        val r = host().resolveBlank(2.0, 60.0, 0.5, 10.0)
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertTrue(r.recovered)
        assertEquals(10.0, r.fallbackLengthMm, 1e-9)
    }

    @Test
    fun `undersize weight clamps to lower bound`() {
        val r = host().resolveBlank(100.0, 60.0, 0.5, 0.01)
        assertEquals(BlankKind.UNDERSIZE, r.kind)
        assertEquals(0.1, r.fallbackWeightG, 1e-9)
    }

    @Test
    fun `valid input returns none and recovered`() {
        val r = host().resolveBlank(100.0, 60.0, 0.5, 10.0)
        assertEquals(BlankKind.NONE, r.kind)
        assertTrue(r.recovered)
    }

    @Test
    fun `repeated same input yields identical deterministic result`() {
        val h = host()
        val first = h.resolveBlank(1000.0, 2.0, 1.5, 999.0)
        val second = h.resolveBlank(1000.0, 2.0, 1.5, 999.0)
        assertEquals(first, second)
        assertEquals(first, h.state)
    }

    @Test
    fun `fallback result carries default sachet dimensions`() {
        val r = host().resolveBlank(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(TiecordBounds.DEFAULT_LENGTH_MM, r.fallbackLengthMm, 1e-9)
        assertEquals(TiecordBounds.DEFAULT_WIDTH_MM, r.fallbackWidthMm, 1e-9)
        assertEquals(TiecordBounds.DEFAULT_POROSITY, r.fallbackPorosity, 1e-9)
    }

    @Test
    fun `infinite input never throws and clamps deterministically`() {
        val h = host()
        val a = h.resolveBlank(Double.POSITIVE_INFINITY, 60.0, 0.5, 10.0)
        val b = h.resolveBlank(Double.POSITIVE_INFINITY, 60.0, 0.5, 10.0)
        assertEquals(a.kind, b.kind)
        assertEquals(a.fallbackLengthMm, b.fallbackLengthMm, 1e-9)
    }

    @Test
    fun `stats snapshot counts each defect kind and reason`() {
        val h = host()
        h.resolveBlank(0.0, 60.0, 0.5, 10.0)
        h.resolveBlank(100.0, 60.0, 0.0, 10.0)
        h.resolveBlank(100.0, 60.0, 0.5, -3.0)
        h.resolveBlank(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        h.resolveBlank(1000.0, 60.0, 0.5, 10.0)
        h.resolveBlank(2.0, 60.0, 0.5, 10.0)
        val s = h.stats()
        assertEquals(6, s.eventTotal)
        assertEquals(1, s.emptyShapeCount)
        assertEquals(1, s.zeroPorosityCount)
        assertEquals(1, s.negativeWeightCount)
        assertEquals(1, s.allNanCount)
        assertEquals(1, s.oversizeCount)
        assertEquals(1, s.undersizeCount)
        // RECOVERED：零孔隙/超巨/极微各 1，共 3；FALLBACK：空形/负重/全NaN 各 1，共 3。
        assertEquals(3, s.recoveredCount)
        assertEquals(3, s.fallbackCount)
    }

    // 主路径：长 10.0、重 0.1 压下限等号，不属超微，合法收口 NONE。
    @Test
    fun `lower bound equal values valid none`() {
        val r = host().resolveBlank(10.0, 60.0, 0.5, 0.1)
        assertEquals(BlankKind.NONE, r.kind)
        assertTrue(r.recovered)
    }

    // 边界：长 500.0、孔隙 1.0、重 500.0 压上限等号，不属极巨，合法收口 NONE。
    @Test
    fun `upper bound equal values valid none`() {
        val r = host().resolveBlank(500.0, 60.0, 1.0, 500.0)
        assertEquals(BlankKind.NONE, r.kind)
        assertTrue(r.recovered)
    }
}
