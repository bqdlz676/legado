package io.legado.app.core.host.astromark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 星等映射单测：正例（亮星半径透明度）/ 边界（可见上限、合法端点）/
 * 非法（星等越界、空 id、空输入、全不可见、源缺失、复位）三类齐，断言均为具体值。
 */
class AstromarkHostTest {

    private fun hostWith(vararg stars: StarSource): AstromarkHost {
        val h = AstromarkHost()
        h.dispatch(AstromarkEvent.DataReady(stars.toList()))
        return h
    }

    private fun star(id: String, mag: Int) = StarSource(id = id, magTenths = mag)

    @Test
    fun `zero magnitude maps largest radius full opacity`() {
        val h = hostWith(star("vega", 0))
        assertEquals(MarkStage.Ready, h.stage)
        val e = h.state.entries.first()
        assertEquals(14, e.radius)
        assertEquals(100, e.opacity)
        assertTrue(e.visible)
    }

    @Test
    fun `three point five magnitude maps mid radius`() {
        val h = hostWith(star("star-a", 35))
        val e = h.state.entries.first()
        assertEquals(7, e.radius)
        assertEquals(65, e.opacity)
        assertTrue(e.visible)
    }

    @Test
    fun `six point five magnitude sits at visible limit`() {
        val h = hostWith(star("star-b", 65))
        val e = h.state.entries.first()
        assertEquals(1, e.radius)
        assertEquals(35, e.opacity)
        assertTrue(e.visible)
    }

    @Test
    fun `six point four magnitude still visible`() {
        val h = hostWith(star("star-c", 64))
        assertTrue(h.state.entries.first().visible)
        assertEquals(1, h.state.visibleCount)
    }

    @Test
    fun `six point six magnitude falls invisible`() {
        val h = hostWith(star("star-d", 66))
        assertEquals(MarkStage.Empty, h.stage)
        assertFalse(h.state.entries.first().visible)
        assertEquals(1, h.state.invisibleCount)
    }

    @Test
    fun `minus three magnitude clamps to largest radius`() {
        val h = hostWith(star("sirius", -30))
        val e = h.state.entries.first()
        assertEquals(14, e.radius)
        assertEquals(100, e.opacity)
        assertTrue(e.visible)
    }

    @Test
    fun `ten magnitude valid but invisible floor opacity`() {
        val h = hostWith(star("faint", 100))
        val e = h.state.entries.first()
        assertEquals(1, e.radius)
        assertEquals(10, e.opacity)
        assertFalse(e.visible)
    }

    @Test
    fun `magnitude below minus thirty rejected`() {
        val h = hostWith(star("too-bright", -31))
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `magnitude above one hundred rejected`() {
        val h = hostWith(star("too-faint", 101))
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `blank id rejected`() {
        val h = hostWith(star("  ", 10), star("ok", 20))
        assertEquals(1, h.state.entries.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MarkStage.Degraded, h.stage)
    }

    @Test
    fun `empty star list settles empty`() {
        val h = AstromarkHost()
        h.dispatch(AstromarkEvent.DataReady(emptyList()))
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `all invisible lands empty stage`() {
        val h = hostWith(star("f1", 80), star("f2", 90))
        assertEquals(MarkStage.Empty, h.stage)
        assertEquals(0, h.state.visibleCount)
        assertEquals(2, h.state.invisibleCount)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(star("a", 10))
        h.dispatch(AstromarkEvent.DataMissing("星表断了"))
        assertEquals(MarkStage.Failed, h.stage)
        assertEquals("星表断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(star("a", 10), star("b", 20))
        h.dispatch(AstromarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(star("a", 10), star("bad", 200), star(" ", 5))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        val empty = AstromarkStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `last mark and reason track stage`() {
        val ready = hostWith(star("a", 10))
        assertEquals(MarkMark.PLAIN, ready.lastMark)
        assertEquals(null, ready.reason)

        val degraded = hostWith(star("  ", 5), star("ok", 20))
        assertEquals(MarkMark.DEGRADED, degraded.lastMark)

        val failed = hostWith(star("a", 10))
        failed.dispatch(AstromarkEvent.DataMissing("星表断了"))
        assertEquals(MarkMark.INVALID, failed.lastMark)
        assertEquals("星表断了", failed.reason)
    }

    @Test
    fun `event total accumulates and zero branches stay zero`() {
        val h = hostWith(star("a", 10))
        h.dispatch(AstromarkEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["dedupedCount"])
        assertEquals(0, snap["unknownCount"])
        assertEquals(0, snap["clampedCount"])
    }

    @Test
    fun `mixed visible and invisible split counts`() {
        val h = hostWith(star("v", 10), star("f", 90))
        assertEquals(MarkStage.Ready, h.stage)
        assertEquals(2, h.state.entries.size)
        assertEquals(1, h.state.visibleCount)
        assertEquals(1, h.state.invisibleCount)
        assertEquals(12, h.state.entries[0].radius)
        assertEquals(90, h.state.entries[0].opacity)
    }

    @Test
    fun `reset after missing data clears reason and plain mark`() {
        val h = hostWith(star("a", 10))
        h.dispatch(AstromarkEvent.DataMissing("星表断了"))
        h.dispatch(AstromarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(MarkMark.PLAIN, h.lastMark)
    }
}
