package io.legado.app.core.host.bindstitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 针孔排布契约：孔数、孔位、末孔余量、补针判定，逐项断言数值。
 */
class BindstitchHostTest {

    private val host = BindstitchHost()

    @Test
    fun negativeHeightFails() {
        val r = host.resolve(BindstitchInput(-1, 10))
        assertTrue(r is BindstitchResult.Failed)
        assertEquals(1, (r as BindstitchResult.Failed).code)
        assertEquals("bind.stitch.illegal_height", r.reasonKey)
    }

    @Test
    fun zeroPitchFails() {
        val r = host.resolve(BindstitchInput(30, 0))
        assertTrue(r is BindstitchResult.Failed)
        assertEquals(2, (r as BindstitchResult.Failed).code)
    }

    @Test
    fun negativePitchFails() {
        assertTrue(host.resolve(BindstitchInput(30, -3)) is BindstitchResult.Failed)
    }

    @Test
    fun zeroHeightIsEmptyState() {
        val r = host.resolve(BindstitchInput(0, 10))
        assertTrue(r is BindstitchResult.Empty)
        assertEquals("bind.stitch.no_height", (r as BindstitchResult.Empty).reasonKey)
    }

    @Test
    fun shortSpineDegradesToSingleHole() {
        val r = host.resolve(BindstitchInput(6, 10))
        assertTrue(r is BindstitchResult.Degraded)
        val d = r as BindstitchResult.Degraded
        assertEquals(1, d.holeCount)
        assertEquals(0, d.soleY)
        assertEquals("bind.stitch.short_spine", d.reasonKey)
    }

    @Test
    fun exactDivisionGivesNoRemainder() {
        val r = host.resolve(BindstitchInput(30, 10)) as BindstitchResult.Ready
        assertEquals(3, r.holeCount)
        assertEquals(listOf(0, 10, 20), r.holeY)
        assertEquals(0, r.tailRemainder)
        assertFalse(r.needExtraStitch)
    }

    @Test
    fun smallRemainderDoesNotNeedExtra() {
        val r = host.resolve(BindstitchInput(25, 10)) as BindstitchResult.Ready
        assertEquals(2, r.holeCount)
        assertEquals(5, r.tailRemainder)
        assertFalse(r.needExtraStitch)
    }

    @Test
    fun largeRemainderTriggersExtraStitch() {
        val r = host.resolve(BindstitchInput(27, 10)) as BindstitchResult.Ready
        assertEquals(7, r.tailRemainder)
        assertTrue(r.needExtraStitch)
    }

    @Test
    fun positionsListCoversEveryHole() {
        assertEquals(listOf(0, 10, 20, 30), host.holePositions(40, 10))
        assertEquals(emptyList<Int>(), host.holePositions(40, 0))
        assertEquals(emptyList<Int>(), host.holePositions(0, 10))
    }

    @Test
    fun tailRemainderMatchesModulo() {
        assertEquals(5, host.tailRemainder(25, 10))
        assertEquals(0, host.tailRemainder(30, 10))
        assertEquals(0, host.tailRemainder(25, 0))
    }

    @Test
    fun extraBoundaryIsTwoThirdsPitch() {
        assertFalse(host.needExtraStitch(26, 10))
        assertTrue(host.needExtraStitch(27, 10))
        assertFalse(host.needExtraStitch(30, 10))
    }

    @Test
    fun holeYAtClampsOutOfRange() {
        assertEquals(20, host.holeYAt(2, 30, 10))
        assertEquals(30, host.holeYAt(99, 30, 10))
        assertEquals(0, host.holeYAt(-1, 30, 10))
        assertEquals(0, host.holeYAt(2, 30, 0))
    }

    @Test
    fun extraStitchYSitsBetweenLastHoleAndBottom() {
        assertEquals(23, host.extraStitchY(27, 10))
        assertEquals(30, host.extraStitchY(30, 10))
        assertEquals(0, host.extraStitchY(27, 0))
    }

    @Test
    fun statsCountHolesAndExtra() {
        val r = host.resolve(BindstitchInput(27, 10))
        val s = BindstitchStats.of(r)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.holeTotal)
        assertEquals(1, s.extraCount)
        assertEquals("Ready", BindstitchStats.stateOf(r))
    }

    @Test
    fun statsMergeSumsHoleAndExtra() {
        val a = BindstitchStats(readyCount = 1, holeTotal = 3, extraCount = 1)
        val b = BindstitchStats(degradedCount = 1, holeTotal = 1)
        val m = BindstitchStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(4, m.holeTotal)
        assertEquals(1, m.extraCount)
    }
}
