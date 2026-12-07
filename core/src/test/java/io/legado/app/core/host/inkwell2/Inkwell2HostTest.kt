package io.legado.app.core.host.inkwell2

import io.legado.app.core.host.inkwell2.Inkwell2Host
import io.legado.app.core.host.inkwell2.Well2Event
import io.legado.app.core.host.inkwell2.Well2Mark
import io.legado.app.core.host.inkwell2.Well2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨池边界宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkwell2HostTest {

    @Test
    fun `fresh host starts empty with zero counts`() {
        val h = Inkwell2Host()
        assertEquals(Well2Stage.Empty, h.stage)
        assertEquals(0, h.state.retainedCount)
        assertEquals(0, h.state.recycledCount)
        assertEquals(Well2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `canvas sets usable rectangle inside safe pad`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 400, height = 300, safePad = 20))
        assertEquals(Well2Stage.Ready, h.stage)
        assertEquals(20, h.state.rect.x)
        assertEquals(20, h.state.rect.y)
        assertEquals(360, h.state.rect.w)
        assertEquals(260, h.state.rect.h)
    }

    @Test
    fun `particle inside rectangle is retained with edge distance`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 400, height = 300, safePad = 20))
        h.dispatch(Well2Event.PlaceParticle(x = 200, y = 150))
        assertEquals(1, h.state.retainedCount)
        assertFalse(h.state.lastRecycled)
        assertEquals(129, h.state.edgeDist)
    }

    @Test
    fun `particle outside rectangle is recycled with negative distance`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 400, height = 300, safePad = 20))
        h.dispatch(Well2Event.PlaceParticle(x = -5, y = 150))
        assertEquals(1, h.state.recycledCount)
        assertTrue(h.state.lastRecycled)
        assertEquals(-25, h.state.edgeDist)
    }

    @Test
    fun `width above max clamps back and degrades`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 9000, height = 300, safePad = 10))
        assertEquals(4096, h.state.spec.width)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Well2Stage.Degraded, h.stage)
    }

    @Test
    fun `height below one clamps to one`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 200, height = -8, safePad = 5))
        assertEquals(1, h.state.spec.height)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `safe pad above half min side clamps down`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 100, height = 100, safePad = 60))
        assertEquals(50, h.state.spec.safePad)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative safe pad clamps to zero`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 120, height = 120, safePad = -4))
        assertEquals(0, h.state.spec.safePad)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `canvas beyond hard boundary fails host`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 20_000_000, height = 300, safePad = 10))
        assertEquals(Well2Stage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `place before canvas is rejected`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.PlaceParticle(x = 1, y = 1))
        assertEquals(Well2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `identical repeat canvas is idempotent`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 320, height = 240, safePad = 16))
        h.dispatch(Well2Event.SetCanvas(width = 320, height = 240, safePad = 16))
        assertEquals(Well2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `particle at inner corner keeps zero edge distance`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 200, height = 200, safePad = 10))
        h.dispatch(Well2Event.PlaceParticle(x = 10, y = 10))
        assertEquals(0, h.state.edgeDist)
        assertFalse(h.state.lastRecycled)
    }

    @Test
    fun `reset returns to empty and clears counts`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 300, height = 300, safePad = 12))
        h.dispatch(Well2Event.PlaceParticle(x = 5, y = 5))
        h.dispatch(Well2Event.Reset)
        assertEquals(Well2Stage.Empty, h.stage)
        assertEquals(0, h.state.retainedCount)
        assertEquals(0, h.state.recycledCount)
        assertFalse(h.state.lastRecycled)
    }

    @Test
    fun `failed host rejects later placements`() {
        val h = Inkwell2Host()
        h.dispatch(Well2Event.SetCanvas(width = 20_000_000, height = 300, safePad = 10))
        h.dispatch(Well2Event.PlaceParticle(x = 1, y = 1))
        assertEquals(Well2Stage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
