package io.legado.app.core.host.bindgap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帖间缝隙契约：缝隙、加衬判定、衬条数、张力边界，逐项断言数值。
 */
class BindgapHostTest {

    private val host = BindgapHost()

    @Test
    fun negativeThicknessFails() {
        val r = host.resolve(BindgapInput(-1, 500))
        assertTrue(r is BindgapResult.Failed)
        assertEquals(1, (r as BindgapResult.Failed).code)
        assertEquals("bind.gap.illegal_thickness", r.reasonKey)
    }

    @Test
    fun tensionBelowZeroFails() {
        val r = host.resolve(BindgapInput(100, -1))
        assertTrue(r is BindgapResult.Failed)
        assertEquals(2, (r as BindgapResult.Failed).code)
    }

    @Test
    fun tensionAboveThousandFails() {
        val r = host.resolve(BindgapInput(100, 1001))
        assertTrue(r is BindgapResult.Failed)
        assertEquals(2, (r as BindgapResult.Failed).code)
        assertEquals("bind.gap.illegal_tension", r.reasonKey)
    }

    @Test
    fun zeroThicknessIsEmptyState() {
        val r = host.resolve(BindgapInput(0, 500))
        assertTrue(r is BindgapResult.Empty)
        assertEquals("bind.gap.no_thickness", (r as BindgapResult.Empty).reasonKey)
    }

    @Test
    fun maxTensionIsDegraded() {
        val r = host.resolve(BindgapInput(100, 1000))
        assertTrue(r is BindgapResult.Degraded)
        val d = r as BindgapResult.Degraded
        assertEquals(0, d.gap)
        assertEquals("bind.gap.max_tension", d.reasonKey)
    }

    @Test
    fun looseBindingOpensFullGapWithLiners() {
        val r = host.resolve(BindgapInput(100, 0)) as BindgapResult.Ready
        assertEquals(100, r.gap)
        assertTrue(r.needInsert)
        assertEquals(4, r.insertCount)
        assertEquals(1000, r.relaxedMilli)
    }

    @Test
    fun tightBindingLeavesNoLiner() {
        val r = host.resolve(BindgapInput(100, 800)) as BindgapResult.Ready
        assertEquals(20, r.gap)
        assertFalse(r.needInsert)
        assertEquals(0, r.insertCount)
        assertEquals(200, r.relaxedMilli)
    }

    @Test
    fun linerBoundaryKeepsOneLiner() {
        val r = host.resolve(BindgapInput(100, 750)) as BindgapResult.Ready
        assertEquals(25, r.gap)
        assertTrue(r.needInsert)
        assertEquals(1, r.insertCount)
    }

    @Test
    fun gapBetweenGuardsInvalidInput() {
        assertEquals(0, host.gapBetween(-1, 500))
        assertEquals(0, host.gapBetween(100, 1001))
        assertEquals(0, host.gapBetween(0, 500))
        assertEquals(50, host.gapBetween(100, 500))
    }

    @Test
    fun linerUnitStaysAtLeastOne() {
        assertEquals(25, host.linerUnit(100))
        assertEquals(1, host.linerUnit(4))
        assertEquals(1, host.linerUnit(3))
        assertEquals(0, host.linerUnit(0))
    }

    @Test
    fun linerCountZeroWhenNoLinerNeeded() {
        assertEquals(0, host.linerCount(100, 800))
        assertEquals(4, host.linerCount(100, 0))
        assertEquals(3, host.linerCount(3, 0))
    }

    @Test
    fun relaxedMilliMirrorsTension() {
        assertEquals(700, host.relaxedMilli(300))
        assertEquals(0, host.relaxedMilli(1000))
        assertEquals(0, host.relaxedMilli(-1))
    }

    @Test
    fun tensionHeadroomCountsToMax() {
        assertEquals(800, host.tensionHeadroom(200))
        assertEquals(0, host.tensionHeadroom(1000))
        assertEquals(0, host.tensionHeadroom(1001))
    }

    @Test
    fun statsCountReadyAndAccumulateGap() {
        val r = host.resolve(BindgapInput(100, 0))
        val s = BindgapStats.of(r)
        assertEquals(1, s.readyCount)
        assertEquals(100, s.gapTotal)
        assertEquals(4, s.linerTotal)
        assertEquals("Ready", BindgapStats.stateOf(r))
    }

    @Test
    fun statsMergeSumsGapAndLiner() {
        val a = BindgapStats(readyCount = 1, gapTotal = 100, linerTotal = 4)
        val b = BindgapStats(degradedCount = 1, gapTotal = 0)
        val m = BindgapStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(100, m.gapTotal)
        assertEquals(4, m.linerTotal)
    }
}
