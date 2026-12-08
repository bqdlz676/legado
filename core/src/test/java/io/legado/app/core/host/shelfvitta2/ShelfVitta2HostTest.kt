package io.legado.app.core.host.shelfvitta2

import io.legado.app.core.host.shelfvitta2.Shelfvitta2Event
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Host
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Mark
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Stage
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 束带饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfVitta2HostTest {

    @Test
    fun `fresh host starts empty with zero fillet and not frayed`() {
        val h = ShelfVitta2Host()
        assertEquals(ShelfVitta2Stage.Empty, h.stage)
        assertEquals(0f, h.state.fillet, 1e-6f)
        assertFalse(h.state.frayed)
    }

    @Test
    fun `set bands lands ready with configured bands`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        assertEquals(ShelfVitta2Stage.Ready, h.stage)
        assertEquals(3, h.state.spec.bands)
    }

    @Test
    fun `seven bands and full ribbon computes full fillet`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(7))
        h.dispatch(Shelfvitta2Event.SetRibbon(70))
        assertEquals(1f, h.state.fillet, 1e-6f)
        assertEquals(ShelfVitta2Stage.Ready, h.stage)
    }

    @Test
    fun `one band and thin ribbon computes baseline fillet`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(1))
        h.dispatch(Shelfvitta2Event.SetRibbon(10))
        assertEquals(0.1429f, h.state.fillet, 1e-3f)
    }

    @Test
    fun `mid values compute halfway fillet`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(4))
        h.dispatch(Shelfvitta2Event.SetRibbon(40))
        assertEquals(0.5714f, h.state.fillet, 1e-3f)
    }

    @Test
    fun `bands below one and above seven both clamp`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(0))
        assertEquals(1, h.state.spec.bands)
        h.dispatch(Shelfvitta2Event.SetBands(9))
        assertEquals(7, h.state.spec.bands)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfVitta2Stage.Degraded, h.stage)
    }

    @Test
    fun `ribbon below ten and above seventy both clamp`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        h.dispatch(Shelfvitta2Event.SetRibbon(4))
        assertEquals(10, h.state.spec.ribbonMm)
        h.dispatch(Shelfvitta2Event.SetRibbon(80))
        assertEquals(70, h.state.spec.ribbonMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ribbon sixteen marks frayed and counts`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        h.dispatch(Shelfvitta2Event.SetRibbon(16))
        assertTrue(h.state.frayed)
        assertEquals(1, h.stats.frayedCount)
        assertEquals(ShelfVitta2Stage.Degraded, h.stage)
        assertEquals(ShelfVitta2Mark.FRAYED, h.lastMark)
    }

    @Test
    fun `re-issuing bands after frayed does not double count`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        h.dispatch(Shelfvitta2Event.SetRibbon(16))
        assertEquals(1, h.stats.frayedCount)
        // 同态再发束数：散边仍成立，束数事件只回读，计数不再增加。
        h.dispatch(Shelfvitta2Event.SetBands(2))
        assertTrue(h.state.frayed)
        assertEquals(1, h.stats.frayedCount)
    }

    @Test
    fun `ribbon twenty stays not frayed`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        h.dispatch(Shelfvitta2Event.SetRibbon(20))
        assertFalse(h.state.frayed)
        assertEquals(0, h.stats.frayedCount)
    }

    @Test
    fun `repeated same bands is idempotent and state unchanged`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        val before = h.state.fillet
        h.dispatch(Shelfvitta2Event.SetBands(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfVitta2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.fillet, 1e-6f)
        assertEquals(3, h.state.spec.bands)
    }

    @Test
    fun `repeated same ribbon is idempotent`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(3))
        h.dispatch(Shelfvitta2Event.SetRibbon(40))
        h.dispatch(Shelfvitta2Event.SetRibbon(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(40, h.state.spec.ribbonMm)
    }

    @Test
    fun `ribbon before bands is rejected and stays empty`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetRibbon(40))
        assertEquals(ShelfVitta2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(ShelfVitta2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `second rejected event still counts rejection without success`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetRibbon(16))
        h.dispatch(Shelfvitta2Event.SetRibbon(20))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(0, h.state.spec.ribbonMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(0))
        h.dispatch(Shelfvitta2Event.SetRibbon(80))
        h.dispatch(Shelfvitta2Event.Reset)
        assertEquals(ShelfVitta2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.bands)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfVitta2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `bands only leaves fillet zero and frayed false under guard`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(7))
        assertEquals(ShelfVitta2Stage.Ready, h.stage)
        assertEquals(0f, h.state.fillet, 1e-6f)
        assertFalse(h.state.frayed)
    }

    @Test
    fun `ribbon below lower bound clamps to ten and still counts frayed`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(7))
        h.dispatch(Shelfvitta2Event.SetRibbon(5))
        assertEquals(10, h.state.spec.ribbonMm)
        assertTrue(h.state.frayed)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.frayedCount)
    }

    @Test
    fun `moving ribbon off threshold clears snapshot flag`() {
        val h = ShelfVitta2Host()
        h.dispatch(Shelfvitta2Event.SetBands(4))
        h.dispatch(Shelfvitta2Event.SetRibbon(16))
        assertTrue(h.state.frayed)
        h.dispatch(Shelfvitta2Event.SetRibbon(20))
        assertFalse(h.state.frayed)
        assertEquals(1, h.stats.frayedCount)
    }
}
