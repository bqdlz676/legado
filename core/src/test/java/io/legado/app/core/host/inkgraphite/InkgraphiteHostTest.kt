package io.legado.app.core.host.inkgraphite

import io.legado.app.core.host.inkgraphite.GraphiteSpec
import io.legado.app.core.host.inkgraphite.InkgraphiteEvent
import io.legado.app.core.host.inkgraphite.InkgraphiteHost
import io.legado.app.core.host.inkgraphite.InkgraphiteMark
import io.legado.app.core.host.inkgraphite.InkgraphiteStage
import io.legado.app.core.host.inkgraphite.InkgraphiteStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石墨墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgraphiteHostTest {

    @Test
    fun `fresh host starts empty with zero sheen and no flake`() {
        val h = InkgraphiteHost()
        assertEquals(InkgraphiteStage.Empty, h.stage)
        assertEquals(0f, h.state.sheen, 1e-4f)
        assertFalse(h.state.flaked)
        assertEquals(1f, h.state.spec.flakeMicron, 1e-4f)
        assertEquals(0f, h.state.spec.crushForceN, 1e-4f)
    }

    @Test
    fun `set flake seeds condition and lands ready`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        assertEquals(InkgraphiteStage.Ready, h.stage)
        assertEquals(40f, h.state.spec.flakeMicron, 1e-4f)
        assertEquals(0.2f, h.state.sheen, 1e-4f)
    }

    @Test
    fun `crush force blends into sheen`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(150f))
        assertEquals(0.5f, h.state.sheen, 1e-4f)
    }

    @Test
    fun `flake out of range clamps to bounds`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(0.5f))
        assertEquals(1f, h.state.spec.flakeMicron, 1e-4f)
        h.dispatch(InkgraphiteEvent.SetFlake(100f))
        assertEquals(80f, h.state.spec.flakeMicron, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkgraphiteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `crush out of range clamps to bounds`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(-10f))
        assertEquals(0f, h.state.spec.crushForceN, 1e-4f)
        h.dispatch(InkgraphiteEvent.SetCrush(400f))
        assertEquals(300f, h.state.spec.crushForceN, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high pressure flags flaked and counts it`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(260f))
        assertEquals(0.72f, h.state.sheen, 1e-4f)
        assertTrue(h.state.flaked)
        assertEquals(1, h.stats.flakedCount)
        assertEquals(InkgraphiteMark.FLAKED, h.lastMark)
        assertEquals(InkgraphiteStage.Degraded, h.stage)
    }

    @Test
    fun `set crush before flake is rejected and stays empty`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetCrush(150f))
        assertEquals(InkgraphiteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgraphiteMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.crushForceN, 1e-4f)
    }

    @Test
    fun `repeating same flake and crush is idempotent`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(150f))
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(150f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkgraphiteMark.IDEMPOTENT, h.lastMark)
        assertEquals(150f, h.state.spec.crushForceN, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped flake still counts clamped not idempotent`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(0.5f))
        h.dispatch(InkgraphiteEvent.SetFlake(0.5f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `crush at exactly two forty does not flake`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(240f))
        assertEquals(0.68f, h.state.sheen, 1e-4f)
        assertFalse(h.state.flaked)
        assertEquals(0, h.stats.flakedCount)
    }

    @Test
    fun `max terms reach full sheen and cross flake gate`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(80f))
        h.dispatch(InkgraphiteEvent.SetCrush(300f))
        assertEquals(1f, h.state.sheen, 1e-4f)
        assertTrue(h.state.flaked)
        assertEquals(InkgraphiteStage.Degraded, h.stage)
    }

    @Test
    fun `min terms keep minimal sheen`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(1f))
        h.dispatch(InkgraphiteEvent.SetCrush(0f))
        assertEquals(0.005f, h.state.sheen, 1e-4f)
        assertFalse(h.state.flaked)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(260f))
        h.dispatch(InkgraphiteEvent.Reset)
        assertEquals(InkgraphiteStage.Empty, h.stage)
        assertFalse(h.state.flaked)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite crush enters failed and later events are rejected`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(Float.NaN))
        assertEquals(InkgraphiteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkgraphiteEvent.SetFlake(50f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgraphiteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(Float.POSITIVE_INFINITY))
        assertEquals(InkgraphiteStage.Failed, h.stage)
        h.dispatch(InkgraphiteEvent.Reset)
        assertEquals(InkgraphiteStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(0.5f))
        h.dispatch(InkgraphiteEvent.SetFlake(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkgraphiteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(GraphiteSpec(1f, 0f), h.state.spec)
    }

    @Test
    fun `failed reason names crush field`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(Float.NaN))
        assertTrue(h.reason!!.contains("压力"))
    }

    @Test
    fun `failed reason names flake field`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(Float.POSITIVE_INFINITY))
        assertEquals(InkgraphiteStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("鳞径"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgraphiteHost()
        h.dispatch(InkgraphiteEvent.SetFlake(40f))
        h.dispatch(InkgraphiteEvent.SetCrush(Float.POSITIVE_INFINITY))
        h.dispatch(InkgraphiteEvent.Reset)
        assertEquals(InkgraphiteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkgraphiteMark.PLAIN, h.lastMark)
    }
}
