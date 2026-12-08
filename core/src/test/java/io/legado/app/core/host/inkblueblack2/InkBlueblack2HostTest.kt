package io.legado.app.core.host.inkblueblack2

import io.legado.app.core.host.inkblueblack2.Inkblueblack2Event
import io.legado.app.core.host.inkblueblack2.InkBlueblack2Host
import io.legado.app.core.host.inkblueblack2.Inkblueblack2Mark
import io.legado.app.core.host.inkblueblack2.Inkblueblack2Stage
import io.legado.app.core.host.inkblueblack2.InkBlueblack2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓝黑配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkBlueblack2HostTest {

    @Test
    fun `fresh host starts empty with zero midnight and not muddy`() {
        val h = InkBlueblack2Host()
        assertEquals(Inkblueblack2Stage.Empty, h.stage)
        assertEquals(0f, h.state.midnight, 1e-6f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `set carbon lands ready with configured carbon`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        assertEquals(Inkblueblack2Stage.Ready, h.stage)
        assertEquals(11, h.state.spec.carbon)
    }

    @Test
    fun `full carbon and full indigo compute full midnight`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(22))
        h.dispatch(Inkblueblack2Event.SetIndigo(1f))
        assertEquals(1f, h.state.midnight, 1e-6f)
        // indigoRatio=1 > 0.9 muddy 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkblueblack2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero carbon and zero indigo compute zero midnight`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(0))
        h.dispatch(Inkblueblack2Event.SetIndigo(0f))
        assertEquals(0f, h.state.midnight, 1e-6f)
    }

    @Test
    fun `half carbon and half indigo compute half midnight`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        h.dispatch(Inkblueblack2Event.SetIndigo(0.5f))
        assertEquals(0.5f, h.state.midnight, 1e-6f)
    }

    @Test
    fun `carbon below zero and above twenty two both clamp`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(-3))
        assertEquals(0, h.state.spec.carbon)
        h.dispatch(Inkblueblack2Event.SetCarbon(30))
        assertEquals(22, h.state.spec.carbon)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkblueblack2Stage.Degraded, h.stage)
    }

    @Test
    fun `indigo below zero and above one both clamp`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        h.dispatch(Inkblueblack2Event.SetIndigo(-0.2f))
        assertEquals(0f, h.state.spec.indigoRatio, 1e-6f)
        h.dispatch(Inkblueblack2Event.SetIndigo(1.2f))
        assertEquals(1f, h.state.spec.indigoRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy indigo marks muddy and counts`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        h.dispatch(Inkblueblack2Event.SetIndigo(0.95f))
        assertTrue(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
        assertEquals(Inkblueblack2Stage.Degraded, h.stage)
        assertEquals(Inkblueblack2Mark.MUDDY, h.lastMark)
    }

    @Test
    fun `indigo at ninety stays not muddy`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        h.dispatch(Inkblueblack2Event.SetIndigo(0.9f))
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
    }

    @Test
    fun `repeated same carbon is idempotent and state unchanged`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        val before = h.state.midnight
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkblueblack2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.midnight, 1e-6f)
        assertEquals(11, h.state.spec.carbon)
    }

    @Test
    fun `repeated same indigo is idempotent`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        h.dispatch(Inkblueblack2Event.SetIndigo(0.5f))
        h.dispatch(Inkblueblack2Event.SetIndigo(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.indigoRatio, 1e-6f)
    }

    @Test
    fun `indigo before carbon is rejected and stays empty`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetIndigo(0.5f))
        assertEquals(Inkblueblack2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkblueblack2Mark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.indigoRatio, 1e-6f)
    }

    @Test
    fun `nan indigo fails the host`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetIndigo(Float.NaN))
        assertEquals(Inkblueblack2Stage.Failed, h.stage)
        assertEquals(Inkblueblack2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite indigo fails the host`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetIndigo(Float.POSITIVE_INFINITY))
        assertEquals(Inkblueblack2Stage.Failed, h.stage)
        assertEquals(Inkblueblack2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetIndigo(Float.NaN))
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        assertEquals(Inkblueblack2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkblueblack2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `muddy is not judged before indigo setter succeeds`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(11))
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(-3))
        h.dispatch(Inkblueblack2Event.SetIndigo(1.2f))
        h.dispatch(Inkblueblack2Event.Reset)
        assertEquals(Inkblueblack2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.carbon)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetCarbon(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkBlueblack2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names indigo field`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetIndigo(Float.NaN))
        assertTrue(h.reason!!.contains("靛蓝"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkBlueblack2Host()
        h.dispatch(Inkblueblack2Event.SetIndigo(Float.POSITIVE_INFINITY))
        h.dispatch(Inkblueblack2Event.Reset)
        assertEquals(Inkblueblack2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkblueblack2Mark.PLAIN, h.lastMark)
    }
}
