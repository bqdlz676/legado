package io.legado.app.core.host.astroscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 星宿定位单测：正例（宿内落位、距度偏移）/ 边界（赤经赤纬极值、赤道）/
 * 非法（越界夹紧、空输入、源缺失、复位）三类齐，断言均为具体值。
 */
class AstroscanHostTest {

    private fun hostWith(vararg points: SkyPoint): AstroscanHost {
        val h = AstroscanHost()
        h.dispatch(AstroscanEvent.DataReady(points.toList()))
        return h
    }

    @Test
    fun `point at ra zero lands jiao mansion head`() {
        val h = hostWith(SkyPoint(ra = 0, dec = 20))
        assertEquals(ScanStage.Ready, h.stage)
        assertEquals("角", h.state.entries.first().mansionName)
        assertEquals(0, h.state.entries.first().withinSpan)
        assertEquals("北", h.state.entries.first().hemisphere)
    }

    @Test
    fun `point inside jiao keeps within span offset`() {
        val h = hostWith(SkyPoint(ra = 11, dec = -10))
        assertEquals("角", h.state.entries.first().mansionName)
        assertEquals(11, h.state.entries.first().withinSpan)
        assertEquals("南", h.state.entries.first().hemisphere)
    }

    @Test
    fun `boundary ra twelve falls into kang head`() {
        val h = hostWith(SkyPoint(ra = 12, dec = 0))
        assertEquals("亢", h.state.entries.first().mansionName)
        assertEquals(0, h.state.entries.first().withinSpan)
        assertEquals("赤道", h.state.entries.first().hemisphere)
    }

    @Test
    fun `point at last ra lands zhen tail`() {
        val h = hostWith(SkyPoint(ra = 364, dec = 5))
        assertEquals("轸", h.state.entries.first().mansionName)
        assertEquals(16, h.state.entries.first().withinSpan)
    }

    @Test
    fun `dou mansion head at ra seventy five`() {
        val h = hostWith(SkyPoint(ra = 75, dec = 0))
        assertEquals("斗", h.state.entries.first().mansionName)
        assertEquals(0, h.state.entries.first().withinSpan)
    }

    @Test
    fun `inside dou keeps offset twenty five`() {
        val h = hostWith(SkyPoint(ra = 100, dec = 0))
        assertEquals("斗", h.state.entries.first().mansionName)
        assertEquals(25, h.state.entries.first().withinSpan)
    }

    @Test
    fun `ra beyond upper bound clamps to three sixty four`() {
        val h = hostWith(SkyPoint(ra = 400, dec = 0))
        assertEquals(ScanStage.Degraded, h.stage)
        assertTrue(h.state.entries.first().clamped)
        assertEquals(364, h.state.entries.first().ra)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ra below zero clamps to zero`() {
        val h = hostWith(SkyPoint(ra = -5, dec = 0))
        assertEquals(ScanStage.Degraded, h.stage)
        assertEquals(0, h.state.entries.first().ra)
        assertEquals("角", h.state.entries.first().mansionName)
    }

    @Test
    fun `dec beyond ninety clamps to pole`() {
        val h = hostWith(SkyPoint(ra = 10, dec = 120))
        assertEquals(90, h.state.entries.first().dec)
        assertEquals("北", h.state.entries.first().hemisphere)
        assertTrue(h.state.entries.first().clamped)
    }

    @Test
    fun `dec below minus ninety clamps to south pole`() {
        val h = hostWith(SkyPoint(ra = 10, dec = -95))
        assertEquals(-90, h.state.entries.first().dec)
        assertEquals("南", h.state.entries.first().hemisphere)
    }

    @Test
    fun `empty point list settles empty`() {
        val h = AstroscanHost()
        h.dispatch(AstroscanEvent.DataReady(emptyList()))
        assertEquals(ScanStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(SkyPoint(ra = 1, dec = 1))
        h.dispatch(AstroscanEvent.DataMissing("星表断了"))
        assertEquals(ScanStage.Failed, h.stage)
        assertEquals("星表断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(SkyPoint(ra = 1, dec = 1), SkyPoint(ra = 20, dec = -2))
        h.dispatch(AstroscanEvent.Reset)
        assertEquals(ScanStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.locatedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(SkyPoint(ra = 500, dec = 0), SkyPoint(ra = 1, dec = 1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(snap.values.any { it < 0 })
        val empty = AstroscanStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `last mark and reason track stage`() {
        val ready = hostWith(SkyPoint(ra = 1, dec = 1))
        assertEquals(ScanMark.PLAIN, ready.lastMark)
        assertEquals(null, ready.reason)

        val degraded = hostWith(SkyPoint(ra = 400, dec = 0))
        assertEquals(ScanMark.DEGRADED, degraded.lastMark)

        val failed = hostWith(SkyPoint(ra = 1, dec = 1))
        failed.dispatch(AstroscanEvent.DataMissing("星表断了"))
        assertEquals(ScanMark.INVALID, failed.lastMark)
        assertEquals("星表断了", failed.reason)
    }

    @Test
    fun `event total accumulates and zero branches stay zero`() {
        val h = hostWith(SkyPoint(ra = 1, dec = 1))
        h.dispatch(AstroscanEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["dedupedCount"])
        assertEquals(0, snap["unknownCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `located count tracks valid entries`() {
        val h = hostWith(SkyPoint(ra = 1, dec = 1), SkyPoint(ra = 20, dec = -2))
        assertEquals(ScanStage.Ready, h.stage)
        assertEquals(2, h.state.locatedCount)
        assertEquals(0, h.state.clampedCount)
    }

    @Test
    fun `reset after missing data clears reason and plain mark`() {
        val h = hostWith(SkyPoint(ra = 1, dec = 1))
        h.dispatch(AstroscanEvent.DataMissing("星表断了"))
        h.dispatch(AstroscanEvent.Reset)
        assertEquals(ScanStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(ScanMark.PLAIN, h.lastMark)
    }
}
