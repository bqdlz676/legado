package io.legado.app.core.host.inkpalegreen

import io.legado.app.core.host.inkpalegreen.InkpalegreenEvent
import io.legado.app.core.host.inkpalegreen.InkpalegreenHost
import io.legado.app.core.host.inkpalegreen.InkpalegreenMark
import io.legado.app.core.host.inkpalegreen.InkpalegreenStage
import io.legado.app.core.host.inkpalegreen.InkpalegreenStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡绿配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpalegreenHostTest {

    @Test
    fun `fresh host starts empty with zero freshness and not ashened`() {
        val h = InkpalegreenHost()
        assertEquals(InkpalegreenStage.Empty, h.stage)
        assertEquals(0f, h.state.freshness, 1e-6f)
        assertFalse(h.state.ashened)
    }

    @Test
    fun `set base lands ready with configured base`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        assertEquals(InkpalegreenStage.Ready, h.stage)
        assertEquals(0.7f, h.state.spec.verdigrisBase, 1e-6f)
    }

    @Test
    fun `full base and no white computes full freshness`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(1f))
        h.dispatch(InkpalegreenEvent.SetWhite(0f))
        assertEquals(1f, h.state.freshness, 1e-6f)
        assertEquals(InkpalegreenStage.Ready, h.stage)
    }

    @Test
    fun `zero base and full white computes zero freshness`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0f))
        h.dispatch(InkpalegreenEvent.SetWhite(1f))
        assertEquals(0f, h.state.freshness, 1e-6f)
    }

    @Test
    fun `mid values compute half freshness`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.5f))
        h.dispatch(InkpalegreenEvent.SetWhite(0.5f))
        assertEquals(0.5f, h.state.freshness, 1e-6f)
    }

    @Test
    fun `base below zero and above one both clamp`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(-0.3f))
        assertEquals(0f, h.state.spec.verdigrisBase, 1e-6f)
        h.dispatch(InkpalegreenEvent.SetBase(1.4f))
        assertEquals(1f, h.state.spec.verdigrisBase, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkpalegreenStage.Degraded, h.stage)
    }

    @Test
    fun `white below zero and above one both clamp`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        h.dispatch(InkpalegreenEvent.SetWhite(-0.2f))
        assertEquals(0f, h.state.spec.whiteMix, 1e-6f)
        h.dispatch(InkpalegreenEvent.SetWhite(1.2f))
        assertEquals(1f, h.state.spec.whiteMix, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy white marks ashened and counts`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        h.dispatch(InkpalegreenEvent.SetWhite(0.86f))
        assertTrue(h.state.ashened)
        assertEquals(1, h.stats.ashenedCount)
        assertEquals(InkpalegreenStage.Degraded, h.stage)
        assertEquals(InkpalegreenMark.ASHENED, h.lastMark)
    }

    @Test
    fun `white at eighty five stays not ashened`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        h.dispatch(InkpalegreenEvent.SetWhite(0.85f))
        assertFalse(h.state.ashened)
        assertEquals(0, h.stats.ashenedCount)
    }

    @Test
    fun `repeated same base is idempotent and state unchanged`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        val before = h.state.freshness
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpalegreenMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.freshness, 1e-6f)
        assertEquals(0.7f, h.state.spec.verdigrisBase, 1e-6f)
    }

    @Test
    fun `repeated same white is idempotent`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(0.7f))
        h.dispatch(InkpalegreenEvent.SetWhite(0.3f))
        h.dispatch(InkpalegreenEvent.SetWhite(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.whiteMix, 1e-6f)
    }

    @Test
    fun `non finite base fails the host`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(Float.NaN))
        assertEquals(InkpalegreenStage.Failed, h.stage)
        assertEquals(InkpalegreenMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(Float.NaN))
        h.dispatch(InkpalegreenEvent.SetWhite(0.3f))
        assertEquals(InkpalegreenStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpalegreenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(-0.3f))
        h.dispatch(InkpalegreenEvent.SetWhite(1.2f))
        h.dispatch(InkpalegreenEvent.Reset)
        assertEquals(InkpalegreenStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.verdigrisBase, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(-0.3f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkpalegreenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names base field`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(Float.NaN))
        assertTrue(h.reason!!.contains("铜绿"))
    }

    @Test
    fun `failed reason names white field`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetWhite(Float.NaN))
        assertTrue(h.reason!!.contains("白调"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpalegreenHost()
        h.dispatch(InkpalegreenEvent.SetBase(Float.POSITIVE_INFINITY))
        h.dispatch(InkpalegreenEvent.Reset)
        assertEquals(InkpalegreenStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpalegreenMark.PLAIN, h.lastMark)
    }
}
