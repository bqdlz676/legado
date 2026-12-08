package io.legado.app.core.host.inkspiritblue

import io.legado.app.core.host.inkspiritblue.InkspiritblueEvent
import io.legado.app.core.host.inkspiritblue.InkspiritblueHost
import io.legado.app.core.host.inkspiritblue.InkspiritblueMark
import io.legado.app.core.host.inkspiritblue.InkspiritblueStage
import io.legado.app.core.host.inkspiritblue.InkspiritblueStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 酒精蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkspiritblueHostTest {

    @Test
    fun `fresh host starts empty with zero clarity and not blooming`() {
        val h = InkspiritblueHost()
        assertEquals(InkspiritblueStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 1e-6f)
        assertFalse(h.state.blooming)
    }

    @Test
    fun `set spirit lands ready with configured spirit`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        assertEquals(InkspiritblueStage.Ready, h.stage)
        assertEquals(8, h.state.spec.spiritParts)
    }

    @Test
    fun `full spirit and no gum computes full clarity`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(16))
        h.dispatch(InkspiritblueEvent.SetGum(0f))
        assertEquals(1f, h.state.clarity, 1e-6f)
        assertEquals(InkspiritblueStage.Ready, h.stage)
    }

    @Test
    fun `zero spirit and full gum computes zero clarity`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(0))
        h.dispatch(InkspiritblueEvent.SetGum(1f))
        assertEquals(0f, h.state.clarity, 1e-6f)
    }

    @Test
    fun `mid values compute half clarity`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(0.5f))
        assertEquals(0.5f, h.state.clarity, 1e-6f)
    }

    @Test
    fun `spirit below zero and above sixteen both clamp`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(-2))
        assertEquals(0, h.state.spec.spiritParts)
        h.dispatch(InkspiritblueEvent.SetSpirit(20))
        assertEquals(16, h.state.spec.spiritParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkspiritblueStage.Degraded, h.stage)
    }

    @Test
    fun `gum below zero and above one both clamp`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(-0.2f))
        assertEquals(0f, h.state.spec.gumRatio, 1e-6f)
        h.dispatch(InkspiritblueEvent.SetGum(1.3f))
        assertEquals(1f, h.state.spec.gumRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy gum marks blooming and counts`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(0.8f))
        assertTrue(h.state.blooming)
        assertEquals(1, h.stats.bloomingCount)
        assertEquals(InkspiritblueStage.Degraded, h.stage)
        assertEquals(InkspiritblueMark.BLOOMING, h.lastMark)
    }

    @Test
    fun `gum at seventy stays not blooming`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(0.7f))
        assertFalse(h.state.blooming)
        assertEquals(0, h.stats.bloomingCount)
    }

    @Test
    fun `repeated same spirit is idempotent and state unchanged`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        val before = h.state.clarity
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkspiritblueMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.clarity, 1e-6f)
        assertEquals(8, h.state.spec.spiritParts)
    }

    @Test
    fun `repeated same gum is idempotent`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(0.3f))
        h.dispatch(InkspiritblueEvent.SetGum(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.gumRatio, 1e-6f)
    }

    @Test
    fun `set gum before spirit is rejected`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetGum(0.3f))
        assertEquals(InkspiritblueStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkspiritblueMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.gumRatio, 1e-6f)
    }

    @Test
    fun `nan gum fails the host`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(Float.NaN))
        assertEquals(InkspiritblueStage.Failed, h.stage)
        assertEquals(InkspiritblueMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite gum fails the host`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(Float.POSITIVE_INFINITY))
        assertEquals(InkspiritblueStage.Failed, h.stage)
        assertEquals(InkspiritblueMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(Float.NaN))
        h.dispatch(InkspiritblueEvent.SetSpirit(12))
        assertEquals(InkspiritblueStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkspiritblueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(-2))
        h.dispatch(InkspiritblueEvent.SetGum(1.3f))
        h.dispatch(InkspiritblueEvent.Reset)
        assertEquals(InkspiritblueStage.Empty, h.stage)
        assertEquals(0, h.state.spec.spiritParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(-2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkspiritblueStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names gum field`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(Float.NaN))
        assertTrue(h.reason!!.contains("胶比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkspiritblueHost()
        h.dispatch(InkspiritblueEvent.SetSpirit(8))
        h.dispatch(InkspiritblueEvent.SetGum(Float.POSITIVE_INFINITY))
        h.dispatch(InkspiritblueEvent.Reset)
        assertEquals(InkspiritblueStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkspiritblueMark.PLAIN, h.lastMark)
    }
}
