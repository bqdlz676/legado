package io.legado.app.core.host.shelfpluteus

import io.legado.app.core.host.shelfpluteus.PluteusEvent
import io.legado.app.core.host.shelfpluteus.ShelfpluteusHost
import io.legado.app.core.host.shelfpluteus.PluteusMark
import io.legado.app.core.host.shelfpluteus.PluteusStage
import io.legado.app.core.host.shelfpluteus.ShelfpluteusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 托板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpluteusHostTest {

    @Test
    fun `fresh host starts empty with zero rigidity and not sagging`() {
        val h = ShelfpluteusHost()
        assertEquals(PluteusStage.Empty, h.stage)
        assertEquals(0f, h.state.rigidity, 1e-6f)
        assertFalse(h.state.sagging)
    }

    @Test
    fun `set shelf lands ready with configured shelf`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(900))
        assertEquals(PluteusStage.Ready, h.stage)
        assertEquals(900, h.state.spec.shelfMm)
    }

    @Test
    fun `full shelf and full brackets compute rigidity zero four`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(1600))
        h.dispatch(PluteusEvent.SetBrackets(8))
        // rigidity=(1600-1600)/1400×0.6+8/8×0.4=0.4；板长 1600>1200 判 sagging，落 Degraded。
        assertEquals(0.4f, h.state.rigidity, 1e-6f)
        assertEquals(PluteusStage.Degraded, h.stage)
    }

    @Test
    fun `short shelf and full brackets cap rigidity at one`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(200))
        h.dispatch(PluteusEvent.SetBrackets(8))
        assertEquals(1f, h.state.rigidity, 1e-6f)
    }

    @Test
    fun `mid shelf and five brackets compute half five rigidity`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(900))
        h.dispatch(PluteusEvent.SetBrackets(5))
        assertEquals(0.55f, h.state.rigidity, 1e-6f)
    }

    @Test
    fun `shelf below two hundred and above sixteen hundred both clamp`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(120))
        assertEquals(200, h.state.spec.shelfMm)
        h.dispatch(PluteusEvent.SetShelf(1800))
        assertEquals(1600, h.state.spec.shelfMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(PluteusStage.Degraded, h.stage)
    }

    @Test
    fun `brackets below two and above eight both clamp`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(900))
        h.dispatch(PluteusEvent.SetBrackets(1))
        assertEquals(2, h.state.spec.brackets)
        h.dispatch(PluteusEvent.SetBrackets(9))
        assertEquals(8, h.state.spec.brackets)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `long shelf marks sagging and counts`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(1300))
        assertTrue(h.state.sagging)
        assertEquals(1, h.stats.saggingCount)
        assertEquals(PluteusStage.Degraded, h.stage)
        assertEquals(PluteusMark.SAGGING, h.lastMark)
    }

    @Test
    fun `shelf at twelve hundred stays not sagging`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(1200))
        assertFalse(h.state.sagging)
        assertEquals(0, h.stats.saggingCount)
    }

    @Test
    fun `repeated same shelf is idempotent and state unchanged`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(900))
        val before = h.state.rigidity
        h.dispatch(PluteusEvent.SetShelf(900))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(PluteusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.rigidity, 1e-6f)
        assertEquals(900, h.state.spec.shelfMm)
    }

    @Test
    fun `repeated same brackets is idempotent`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(900))
        h.dispatch(PluteusEvent.SetBrackets(5))
        h.dispatch(PluteusEvent.SetBrackets(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(5, h.state.spec.brackets)
    }

    @Test
    fun `brackets before shelf is rejected and stays empty`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetBrackets(5))
        assertEquals(PluteusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PluteusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(120))
        h.dispatch(PluteusEvent.SetBrackets(1))
        h.dispatch(PluteusEvent.Reset)
        assertEquals(PluteusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.shelfMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfpluteusHost()
        h.dispatch(PluteusEvent.SetShelf(120))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfpluteusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
