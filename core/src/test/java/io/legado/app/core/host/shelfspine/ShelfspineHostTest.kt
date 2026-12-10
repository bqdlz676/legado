package io.legado.app.core.host.shelfspine

import io.legado.app.core.host.shelfspine.ShelfspineEvent
import io.legado.app.core.host.shelfspine.ShelfspineHost
import io.legado.app.core.host.shelfspine.ShelfspineMark
import io.legado.app.core.host.shelfspine.ShelfspineStage
import io.legado.app.core.host.shelfspine.ShelfspineStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架书脊面状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfspineHostTest {

    @Test
    fun `fresh host starts empty with zero recognizability and not hard to find`() {
        val h = ShelfspineHost()
        assertEquals(ShelfspineStage.Empty, h.stage)
        assertEquals(0f, h.state.recognizability, 1e-4f)
        assertFalse(h.state.hardToFind)
    }

    @Test
    fun `set gap seeds condition and lands ready`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(20f))
        assertEquals(ShelfspineStage.Ready, h.stage)
        assertEquals(20f, h.state.spec.spineGapMm, 1e-4f)
        assertFalse(h.state.hardToFind)
    }

    @Test
    fun `zero gap and zero tilt give full recognizability`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(0f))
        h.dispatch(ShelfspineEvent.SetTilt(0f))
        assertEquals(ShelfspineStage.Ready, h.stage)
        assertEquals(1f, h.state.recognizability, 1e-4f)
        assertFalse(h.state.hardToFind)
    }

    @Test
    fun `negative gap clamps to zero and counts clamped`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(-5f))
        assertEquals(0f, h.state.spec.spineGapMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfspineMark.CLAMPED, h.lastMark)
        assertEquals(ShelfspineStage.Degraded, h.stage)
    }

    @Test
    fun `gap above forty clamps to forty`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(52f))
        assertEquals(40f, h.state.spec.spineGapMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative tilt clamps to zero and counts clamped`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(20f))
        h.dispatch(ShelfspineEvent.SetTilt(-8f))
        assertEquals(0f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfspineMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tilt above thirty clamps to thirty`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(20f))
        h.dispatch(ShelfspineEvent.SetTilt(45f))
        assertEquals(30f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wide gap and steep tilt yield hard to find and count it`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(40f))
        h.dispatch(ShelfspineEvent.SetTilt(30f))
        assertTrue(h.state.hardToFind)
        assertEquals(0f, h.state.recognizability, 1e-4f)
        assertEquals(1, h.stats.hardToFindCount)
        assertEquals(ShelfspineMark.HARDFIND, h.lastMark)
        assertEquals(ShelfspineStage.Degraded, h.stage)
    }

    @Test
    fun `recognizability exactly zero point three is not hard to find`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(20f))
        h.dispatch(ShelfspineEvent.SetTilt(30f))
        assertEquals(0.3f, h.state.recognizability, 1e-4f)
        assertFalse(h.state.hardToFind)
    }

    @Test
    fun `repeating same gap and tilt is idempotent`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(20f))
        h.dispatch(ShelfspineEvent.SetTilt(10f))
        h.dispatch(ShelfspineEvent.SetGap(20f))
        h.dispatch(ShelfspineEvent.SetTilt(10f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfspineMark.IDEMPOTENT, h.lastMark)
        assertEquals(20f, h.state.spec.spineGapMm, 1e-4f)
    }

    @Test
    fun `tilt before gap is rejected and stays empty`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetTilt(10f))
        assertEquals(ShelfspineStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfspineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed and later events are rejected`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(Float.NaN))
        assertEquals(ShelfspineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfspineEvent.SetTilt(10f))
        // fail 分支本身已 rejected+1，后续 reject 再 +1，共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShelfspineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(20f))
        h.dispatch(ShelfspineEvent.SetTilt(10f))
        h.dispatch(ShelfspineEvent.Reset)
        assertEquals(ShelfspineStage.Empty, h.stage)
        assertEquals(0f, h.state.recognizability, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(-5f))
        h.dispatch(ShelfspineEvent.SetGap(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfspineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `infinite gap in either direction enters failed`() {
        val pos = ShelfspineHost()
        pos.dispatch(ShelfspineEvent.SetGap(Float.POSITIVE_INFINITY))
        assertEquals(ShelfspineStage.Failed, pos.stage)
        assertTrue(pos.reason != null)
        val neg = ShelfspineHost()
        neg.dispatch(ShelfspineEvent.SetGap(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfspineStage.Failed, neg.stage)
        assertTrue(neg.reason != null)
    }

    @Test
    fun `remaining hard to find on tilt event does not increment count again`() {
        val h = ShelfspineHost()
        h.dispatch(ShelfspineEvent.SetGap(40f))
        h.dispatch(ShelfspineEvent.SetTilt(30f))
        assertEquals(1, h.stats.hardToFindCount)
        h.dispatch(ShelfspineEvent.SetTilt(28f))
        assertEquals(1, h.stats.hardToFindCount)
        assertTrue(h.state.hardToFind)
    }
}
