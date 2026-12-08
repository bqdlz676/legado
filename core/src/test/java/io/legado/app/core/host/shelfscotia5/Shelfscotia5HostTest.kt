package io.legado.app.core.host.shelfscotia5

import io.legado.app.core.host.shelfscotia5.Shelfscotia5Event
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Host
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Mark
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Stage
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凹弧线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfscotia5HostTest {

    @Test
    fun `fresh host starts empty with zero shadow and not pinched`() {
        val h = Shelfscotia5Host()
        assertEquals(Shelfscotia5Stage.Empty, h.stage)
        assertEquals(0f, h.state.shadow, 1e-6f)
        assertFalse(h.state.pinched)
    }

    @Test
    fun `set channel lands ready with configured channel`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(30))
        assertEquals(Shelfscotia5Stage.Ready, h.stage)
        assertEquals(30, h.state.spec.channelMm)
    }

    @Test
    fun `full channel and full lip computes full shadow`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(60))
        h.dispatch(Shelfscotia5Event.SetLip(50))
        assertEquals(1f, h.state.shadow, 1e-6f)
        assertEquals(Shelfscotia5Stage.Ready, h.stage)
    }

    @Test
    fun `min channel and min lip computes near zero shadow`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(4))
        h.dispatch(Shelfscotia5Event.SetLip(6))
        assertEquals(0.0907f, h.state.shadow, 1e-3f)
    }

    @Test
    fun `mid values compute expected shadow`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(30))
        h.dispatch(Shelfscotia5Event.SetLip(28))
        assertEquals(0.527f, h.state.shadow, 1e-3f)
    }

    @Test
    fun `channel below four and above sixty both clamp`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(-1))
        assertEquals(4, h.state.spec.channelMm)
        h.dispatch(Shelfscotia5Event.SetChannel(61))
        assertEquals(60, h.state.spec.channelMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfscotia5Stage.Degraded, h.stage)
    }

    @Test
    fun `lip below six and above fifty both clamp`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(30))
        h.dispatch(Shelfscotia5Event.SetLip(-2))
        assertEquals(6, h.state.spec.lipMm)
        h.dispatch(Shelfscotia5Event.SetLip(55))
        assertEquals(50, h.state.spec.lipMm)
        // 首条 -2 归一到 6 撞初始 lip=6，幂等早退不计 clamp；仅 55→50 计 1。
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `channel eleven marks pinched and counts`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(11))
        h.dispatch(Shelfscotia5Event.SetLip(20))
        assertTrue(h.state.pinched)
        // Channel 11<12 与 Lip 20 两条事件均落 pinched 分支，各计一次，共 2。
        assertEquals(2, h.stats.pinchedCount)
        assertEquals(Shelfscotia5Stage.Degraded, h.stage)
        assertEquals(Shelfscotia5Mark.PINCHED, h.lastMark)
    }

    @Test
    fun `channel twelve stays not pinched`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(12))
        h.dispatch(Shelfscotia5Event.SetLip(20))
        assertFalse(h.state.pinched)
        assertEquals(0, h.stats.pinchedCount)
    }

    @Test
    fun `repeated same channel is idempotent and state unchanged`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(30))
        h.dispatch(Shelfscotia5Event.SetLip(28))
        val before = h.state.shadow
        h.dispatch(Shelfscotia5Event.SetChannel(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfscotia5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.shadow, 1e-6f)
        assertEquals(30, h.state.spec.channelMm)
    }

    @Test
    fun `repeated same lip is idempotent`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(30))
        h.dispatch(Shelfscotia5Event.SetLip(28))
        h.dispatch(Shelfscotia5Event.SetLip(28))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(28, h.state.spec.lipMm)
    }

    @Test
    fun `lip before channel is rejected and stays empty`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetLip(20))
        assertEquals(Shelfscotia5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfscotia5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(-1))
        h.dispatch(Shelfscotia5Event.SetLip(55))
        h.dispatch(Shelfscotia5Event.Reset)
        assertEquals(Shelfscotia5Stage.Empty, h.stage)
        assertEquals(4, h.state.spec.channelMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfscotia5Host()
        h.dispatch(Shelfscotia5Event.SetChannel(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfscotia5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
