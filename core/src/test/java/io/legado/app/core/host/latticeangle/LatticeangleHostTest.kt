package io.legado.app.core.host.latticeangle

import io.legado.app.core.host.latticeangle.AngleEvent
import io.legado.app.core.host.latticeangle.AngleStage
import io.legado.app.core.host.latticeangle.AngleVerdict
import io.legado.app.core.host.latticeangle.LatticeangleHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 角度测算单测：正例（60 / 90 / 120 度比例正常）/ 边界（30 度过扁、0 与 180 退化、
 * 边长为 0）/ 非法（边长为负、角度越界、装载失败）三类齐，断言均为具体值。
 */
class LatticeangleHostTest {

    private fun host() = LatticeangleHost()

    @Test
    fun `sixty degree rhombus normal`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 60, 2000L))
        assertEquals(AngleStage.Ready, h.stage)
        assertEquals(AngleVerdict.PLAIN, h.lastMark)
        assertEquals(100, h.state.diagShort)
        assertEquals(173, h.state.diagLong)
        assertFalse(h.state.flat)
        assertEquals(60, h.state.acute)
        assertEquals(60, h.state.suggestAngle)
        assertEquals(2000L, h.state.nowMs)
    }

    @Test
    fun `ninety degree diagonals equal`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 90, 2001L))
        assertEquals(AngleStage.Ready, h.stage)
        assertEquals(141, h.state.diagShort)
        assertEquals(141, h.state.diagLong)
        assertEquals(90, h.state.acute)
        assertEquals(90, h.state.suggestAngle)
    }

    @Test
    fun `one hundred twenty degree normal acute sixty`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 120, 2002L))
        assertEquals(AngleStage.Ready, h.stage)
        assertEquals(60, h.state.acute)
        assertEquals(100, h.state.diagShort)
        assertEquals(173, h.state.diagLong)
        assertFalse(h.state.flat)
    }

    @Test
    fun `thirty degree flat degraded`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 30, 2003L))
        assertEquals(AngleStage.Degraded, h.stage)
        assertEquals(AngleVerdict.FLAT, h.lastMark)
        assertEquals(51, h.state.diagShort)
        assertEquals(193, h.state.diagLong)
        assertTrue(h.state.flat)
        assertEquals(30, h.state.acute)
        assertEquals(60, h.state.suggestAngle)
    }

    @Test
    fun `small edge sixty degree`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(40, 60, 2004L))
        assertEquals(AngleStage.Ready, h.stage)
        assertEquals(40, h.state.diagShort)
        assertEquals(69, h.state.diagLong)
        assertFalse(h.state.flat)
    }

    @Test
    fun `zero angle degenerate`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 0, 2005L))
        assertEquals(AngleStage.Degraded, h.stage)
        assertEquals(AngleVerdict.DEGRADED, h.lastMark)
        assertEquals(0, h.state.diagShort)
        assertEquals(200, h.state.diagLong)
    }

    @Test
    fun `one hundred eighty angle degenerate`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 180, 2006L))
        assertEquals(AngleStage.Degraded, h.stage)
        assertEquals(AngleVerdict.DEGRADED, h.lastMark)
        // angle=180 时 cos=-1：qLong=0、qShort=40000，diagLong=max=200、diagShort=min=0（LatticeangleHost.kt L78-81）。
        assertEquals(200, h.state.diagLong)
        assertEquals(0, h.state.diagShort)
    }

    @Test
    fun `edge zero settles empty`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(0, 60, 2007L))
        assertEquals(AngleStage.Empty, h.stage)
        assertEquals(AngleVerdict.INVALID, h.lastMark)
        assertEquals(0, h.state.diagShort)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative edge settles failed`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(-5, 60, 2008L))
        assertEquals(AngleStage.Failed, h.stage)
        assertEquals("edge or angle out of range", h.reason)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative angle settles failed`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, -5, 2009L))
        assertEquals(AngleStage.Failed, h.stage)
        assertEquals(0, h.state.diagShort)
    }

    @Test
    fun `angle over one eighty settles failed`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 185, 2010L))
        assertEquals(AngleStage.Failed, h.stage)
        assertEquals(AngleVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `fault event carries reason`() {
        val h = host()
        h.dispatch(AngleEvent.Fault("angle table missing", 2011L))
        assertEquals(AngleStage.Failed, h.stage)
        assertEquals("angle table missing", h.reason)
    }

    @Test
    fun `reset clears layout`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 60, 2012L))
        h.dispatch(AngleEvent.Reset)
        assertEquals(AngleStage.Empty, h.stage)
        assertEquals(0, h.state.diagShort)
        assertEquals(0, h.state.diagLong)
        assertEquals(0, h.state.suggestAngle)
    }

    @Test
    fun `obtuse one hundred acute eighty normal`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 100, 2013L))
        assertEquals(80, h.state.acute)
        assertFalse(h.state.flat)
    }

    @Test
    fun `stats record measure and flat counts`() {
        val h = host()
        h.dispatch(AngleEvent.Measure(100, 60, 2014L))
        h.dispatch(AngleEvent.Measure(100, 30, 2015L))
        h.dispatch(AngleEvent.Measure(0, 60, 2016L))
        assertEquals(3, h.stats.measureCount)
        assertEquals(1, h.stats.flatCount)
        assertEquals(1, h.stats.emptyCount)
        assertTrue(h.stats.snapshot().containsKey("flatCount"))
    }
}
