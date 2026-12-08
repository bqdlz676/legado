package io.legado.app.core.host.inklacquer

import io.legado.app.core.host.inklacquer.InklacquerEvent
import io.legado.app.core.host.inklacquer.InklacquerHost
import io.legado.app.core.host.inklacquer.InklacquerMark
import io.legado.app.core.host.inklacquer.InklacquerStage
import io.legado.app.core.host.inklacquer.InklacquerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨漆面状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InklacquerHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InklacquerHost()
        assertEquals(InklacquerStage.Empty, h.stage)
        assertEquals(0f, h.state.sheen, 1e-4f)
        assertFalse(h.state.polishAgain)
    }

    @Test
    fun `one coat no polish needs polish again and degrades`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(1))
        h.dispatch(InklacquerEvent.SetPolish(0))
        assertEquals(0.12f, h.state.sheen, 1e-4f)
        assertTrue(h.state.polishAgain)
        assertEquals(1, h.stats.polishAgainCount)
        assertEquals(InklacquerMark.POLISH_AGAIN, h.lastMark)
        assertEquals(InklacquerStage.Degraded, h.stage)
    }

    @Test
    fun `nine coats two hundred polish reaches full sheen`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(9))
        h.dispatch(InklacquerEvent.SetPolish(200))
        assertEquals(1f, h.state.sheen, 1e-4f)
        assertFalse(h.state.polishAgain)
    }

    @Test
    fun `coat below min and above max are clamped and degraded`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(-2))
        assertEquals(0, h.state.spec.coatCount)
        h.dispatch(InklacquerEvent.SetCoat(12))
        assertEquals(9, h.state.spec.coatCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InklacquerStage.Degraded, h.stage)
    }

    @Test
    fun `polish below min and above max are clamped and degraded`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(1))
        h.dispatch(InklacquerEvent.SetPolish(-10))
        assertEquals(0, h.state.spec.polishTurns)
        h.dispatch(InklacquerEvent.SetPolish(250))
        assertEquals(200, h.state.spec.polishTurns)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InklacquerStage.Degraded, h.stage)
    }

    @Test
    fun `zero coat suppresses polish again even at low sheen`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(0))
        h.dispatch(InklacquerEvent.SetPolish(0))
        assertEquals(0f, h.state.sheen, 1e-4f)
        assertFalse(h.state.polishAgain)
    }

    @Test
    fun `mid sheen below threshold still needs polish again`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(4))
        h.dispatch(InklacquerEvent.SetPolish(100))
        assertEquals(0.68f, h.state.sheen, 1e-4f)
        assertTrue(h.state.polishAgain)
    }

    @Test
    fun `sheen above threshold does not need polish again`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(5))
        h.dispatch(InklacquerEvent.SetPolish(100))
        assertEquals(0.8f, h.state.sheen, 1e-4f)
        assertFalse(h.state.polishAgain)
    }

    @Test
    fun `repeated identical coat is idempotent`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(1))
        h.dispatch(InklacquerEvent.SetPolish(40))
        h.dispatch(InklacquerEvent.SetCoat(1))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InklacquerMark.IDEMPOTENT, h.lastMark)
        // SetCoat、SetPolish 两条非幂等成功各 +1；幂等早退不计 success（Host.kt:117）→ 2
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical polish is idempotent`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(1))
        h.dispatch(InklacquerEvent.SetPolish(40))
        h.dispatch(InklacquerEvent.SetPolish(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InklacquerMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting polish before coat stays empty and rejected`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetPolish(40))
        assertEquals(InklacquerStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklacquerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(1))
        h.dispatch(InklacquerEvent.SetPolish(40))
        h.dispatch(InklacquerEvent.Reset)
        assertEquals(InklacquerStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InklacquerHost()
        h.dispatch(InklacquerEvent.SetCoat(12))
        h.dispatch(InklacquerEvent.SetPolish(40))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InklacquerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
