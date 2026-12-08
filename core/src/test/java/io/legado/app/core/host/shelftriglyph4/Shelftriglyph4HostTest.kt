package io.legado.app.core.host.shelftriglyph4

import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Event
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Host
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Mark
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Stage
import io.legado.app.core.host.shelftriglyph4.Shelftriglyph4Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三竖槽饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelftriglyph4HostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and not crowded`() {
        val h = Shelftriglyph4Host()
        assertEquals(Shelftriglyph4Stage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-6f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `set grooves lands ready with configured grooves`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(4))
        assertEquals(Shelftriglyph4Stage.Ready, h.stage)
        assertEquals(4, h.state.spec.grooves)
    }

    @Test
    fun `full grooves and full glyph compute full rhythm`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(6))
        h.dispatch(Shelftriglyph4Event.SetGlyph(140))
        assertEquals(1f, h.state.rhythm, 1e-6f)
        // grooves=6>CROWDED_ABOVE=5 判 crowded，落 Degraded（判据④ KDoc:18、crowdedOf:181、118-121）；rhythm=1f 保留。
        assertEquals(Shelftriglyph4Stage.Degraded, h.stage)
    }

    @Test
    fun `minimum grooves and minimum glyph compute low rhythm`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(2))
        h.dispatch(Shelftriglyph4Event.SetGlyph(30))
        assertEquals(0.2619f, h.state.rhythm, 1e-3f)
    }

    @Test
    fun `mid grooves and mid glyph compute mid rhythm`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(4))
        h.dispatch(Shelftriglyph4Event.SetGlyph(85))
        assertEquals(0.631f, h.state.rhythm, 1e-3f)
    }

    @Test
    fun `grooves below two and above six both clamp`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(-1))
        assertEquals(2, h.state.spec.grooves)
        h.dispatch(Shelftriglyph4Event.SetGrooves(9))
        assertEquals(6, h.state.spec.grooves)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelftriglyph4Stage.Degraded, h.stage)
    }

    @Test
    fun `glyph below thirty and above one forty both clamp`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(4))
        h.dispatch(Shelftriglyph4Event.SetGlyph(10))
        assertEquals(30, h.state.spec.glyphMm)
        h.dispatch(Shelftriglyph4Event.SetGlyph(200))
        assertEquals(140, h.state.spec.glyphMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `six grooves marks crowded and counts`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(6))
        assertTrue(h.state.crowded)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(Shelftriglyph4Stage.Degraded, h.stage)
        assertEquals(Shelftriglyph4Mark.CROWDED, h.lastMark)
    }

    @Test
    fun `five grooves stays not crowded`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(5))
        assertFalse(h.state.crowded)
        assertEquals(0, h.stats.crowdedCount)
    }

    @Test
    fun `repeated same grooves is idempotent and state unchanged`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(4))
        val before = h.state.rhythm
        h.dispatch(Shelftriglyph4Event.SetGrooves(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelftriglyph4Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.rhythm, 1e-6f)
        assertEquals(4, h.state.spec.grooves)
    }

    @Test
    fun `glyph before grooves is rejected and stays empty`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGlyph(80))
        assertEquals(Shelftriglyph4Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelftriglyph4Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats and snapshot baseline`() {
        val h = Shelftriglyph4Host()
        h.dispatch(Shelftriglyph4Event.SetGrooves(-1))
        h.dispatch(Shelftriglyph4Event.SetGlyph(200))
        h.dispatch(Shelftriglyph4Event.Reset)
        assertEquals(Shelftriglyph4Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.grooves)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = Shelftriglyph4Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
