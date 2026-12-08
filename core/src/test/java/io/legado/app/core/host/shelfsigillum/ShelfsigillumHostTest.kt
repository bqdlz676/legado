package io.legado.app.core.host.shelfsigillum

import io.legado.app.core.host.shelfsigillum.ShelfsigillumHost
import io.legado.app.core.host.shelfsigillum.ShelfsigillumMark
import io.legado.app.core.host.shelfsigillum.ShelfsigillumStage
import io.legado.app.core.host.shelfsigillum.ShelfsigillumStats
import io.legado.app.core.host.shelfsigillum.SigillumEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印章状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsigillumHostTest {

    @Test
    fun `fresh host starts empty with zero imprint and not blurry`() {
        val h = ShelfsigillumHost()
        assertEquals(ShelfsigillumStage.Empty, h.stage)
        assertEquals(0f, h.state.imprint, 1e-6f)
        assertFalse(h.state.blurry)
    }

    @Test
    fun `set stamp lands ready with configured stamp width`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(30))
        assertEquals(ShelfsigillumStage.Ready, h.stage)
        assertEquals(30, h.state.spec.stampMm)
    }

    @Test
    fun `full stamp and five presses compute full imprint`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(60))
        h.dispatch(SigillumEvent.SetPresses(5))
        assertEquals(1f, h.state.imprint, 1e-6f)
        // stamp 60>45 判 blurry，落 Degraded。
        assertEquals(ShelfsigillumStage.Degraded, h.stage)
    }

    @Test
    fun `min stamp and one press compute low imprint`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(10))
        h.dispatch(SigillumEvent.SetPresses(1))
        assertEquals(0.1833f, h.state.imprint, 1e-3f)
    }

    @Test
    fun `mid values compute half imprint`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(30))
        h.dispatch(SigillumEvent.SetPresses(3))
        assertEquals(0.55f, h.state.imprint, 1e-6f)
    }

    @Test
    fun `stamp below ten and above sixty both clamp`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(4))
        assertEquals(10, h.state.spec.stampMm)
        h.dispatch(SigillumEvent.SetStamp(72))
        assertEquals(60, h.state.spec.stampMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfsigillumStage.Degraded, h.stage)
    }

    @Test
    fun `presses below one and above five both clamp`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(30))
        h.dispatch(SigillumEvent.SetPresses(0))
        assertEquals(1, h.state.spec.presses)
        h.dispatch(SigillumEvent.SetPresses(9))
        assertEquals(5, h.state.spec.presses)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide stamp marks blurry and counts`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(50))
        assertTrue(h.state.blurry)
        assertEquals(1, h.stats.blurryCount)
        assertEquals(ShelfsigillumStage.Degraded, h.stage)
        assertEquals(ShelfsigillumMark.BLURRY, h.lastMark)
    }

    @Test
    fun `stamp at forty five stays not blurry`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(45))
        assertFalse(h.state.blurry)
        assertEquals(0, h.stats.blurryCount)
    }

    @Test
    fun `repeated same stamp is idempotent and state unchanged`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(30))
        val before = h.state.imprint
        h.dispatch(SigillumEvent.SetStamp(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfsigillumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.imprint, 1e-6f)
        assertEquals(30, h.state.spec.stampMm)
    }

    @Test
    fun `repeated same presses is idempotent`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(30))
        h.dispatch(SigillumEvent.SetPresses(3))
        h.dispatch(SigillumEvent.SetPresses(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.state.spec.presses)
    }

    @Test
    fun `presses before stamp is rejected and stays empty`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetPresses(3))
        assertEquals(ShelfsigillumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsigillumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(4))
        h.dispatch(SigillumEvent.SetPresses(9))
        h.dispatch(SigillumEvent.Reset)
        assertEquals(ShelfsigillumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.stampMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsigillumHost()
        h.dispatch(SigillumEvent.SetStamp(4))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfsigillumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
