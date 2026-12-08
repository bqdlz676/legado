package io.legado.app.core.host.shelfmeasure

import io.legado.app.core.host.shelfmeasure.ShelfmeasureEvent
import io.legado.app.core.host.shelfmeasure.ShelfmeasureHost
import io.legado.app.core.host.shelfmeasure.ShelfmeasureMark
import io.legado.app.core.host.shelfmeasure.ShelfmeasureStage
import io.legado.app.core.host.shelfmeasure.ShelfmeasureStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架量尺状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmeasureHostTest {

    @Test
    fun `fresh host starts empty with zero step and not crowded`() {
        val h = ShelfmeasureHost()
        assertEquals(ShelfmeasureStage.Empty, h.stage)
        assertEquals(0f, h.state.tickStep, 1e-4f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `set tier seeds condition and lands ready`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(300f))
        assertEquals(ShelfmeasureStage.Ready, h.stage)
        assertEquals(300f, h.state.spec.tierHeightDp, 1e-4f)
    }

    @Test
    fun `data ready computes step from tier and count`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(300f))
        h.dispatch(ShelfmeasureEvent.DataReady(5))
        // 300 / (5 + 1) = 50，步距 50，不拥挤。
        assertEquals(50f, h.state.tickStep, 1e-4f)
        assertFalse(h.state.crowded)
        assertEquals(ShelfmeasureStage.Ready, h.stage)
    }

    @Test
    fun `tier below sixty clamps to sixty and counts clamped`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(20f))
        assertEquals(60f, h.state.spec.tierHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmeasureMark.CLAMPED, h.lastMark)
        assertEquals(ShelfmeasureStage.Degraded, h.stage)
    }

    @Test
    fun `tier above four hundred clamps to four hundred`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(520f))
        assertEquals(400f, h.state.spec.tierHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative book count clamps to zero and counts clamped`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(300f))
        h.dispatch(ShelfmeasureEvent.DataReady(-7))
        assertEquals(0, h.state.spec.bookCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmeasureMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `dense layer yields crowded and counts crowded`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(60f))
        h.dispatch(ShelfmeasureEvent.DataReady(30))
        assertTrue(h.state.crowded)
        assertEquals(8f, h.state.tickStep, 1e-4f)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(ShelfmeasureMark.CROWDED, h.lastMark)
        assertEquals(ShelfmeasureStage.Degraded, h.stage)
    }

    @Test
    fun `step below fourteen is crowded but fifteen is not`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(60f))
        h.dispatch(ShelfmeasureEvent.DataReady(3))
        assertFalse(h.state.crowded)
        assertEquals(15f, h.state.tickStep, 1e-4f)
        h.dispatch(ShelfmeasureEvent.DataReady(4))
        assertTrue(h.state.crowded)
        assertEquals(12f, h.state.tickStep, 1e-4f)
    }

    @Test
    fun `repeating same tier and count is idempotent`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(300f))
        h.dispatch(ShelfmeasureEvent.DataReady(5))
        h.dispatch(ShelfmeasureEvent.SetTier(300f))
        h.dispatch(ShelfmeasureEvent.DataReady(5))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfmeasureMark.IDEMPOTENT, h.lastMark)
        assertEquals(50f, h.state.tickStep, 1e-4f)
    }

    @Test
    fun `data ready before tier is rejected and stays empty`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.DataReady(5))
        assertEquals(ShelfmeasureStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmeasureMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite tier enters failed and later events are rejected`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(Float.POSITIVE_INFINITY))
        assertEquals(ShelfmeasureStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfmeasureEvent.DataReady(5))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmeasureMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(300f))
        h.dispatch(ShelfmeasureEvent.DataReady(5))
        h.dispatch(ShelfmeasureEvent.Reset)
        assertEquals(ShelfmeasureStage.Empty, h.stage)
        assertEquals(0f, h.state.tickStep, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(20f))
        h.dispatch(ShelfmeasureEvent.SetTier(20f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfmeasureStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `remaining crowded on tier event does not increment count again`() {
        val h = ShelfmeasureHost()
        h.dispatch(ShelfmeasureEvent.SetTier(60f))
        h.dispatch(ShelfmeasureEvent.DataReady(30))
        assertEquals(1, h.stats.crowdedCount)
        h.dispatch(ShelfmeasureEvent.SetTier(70f))
        assertEquals(1, h.stats.crowdedCount)
        assertTrue(h.state.crowded)
    }
}
