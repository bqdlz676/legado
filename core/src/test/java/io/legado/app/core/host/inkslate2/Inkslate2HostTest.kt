package io.legado.app.core.host.inkslate2

import io.legado.app.core.host.inkslate2.Inkslate2Event
import io.legado.app.core.host.inkslate2.Inkslate2Host
import io.legado.app.core.host.inkslate2.Inkslate2Mark
import io.legado.app.core.host.inkslate2.Inkslate2Stage
import io.legado.app.core.host.inkslate2.Inkslate2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石板灰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkslate2HostTest {

    @Test
    fun `fresh host starts empty with zero opacity and not flaking`() {
        val h = Inkslate2Host()
        assertEquals(Inkslate2Stage.Empty, h.stage)
        assertEquals(0f, h.state.opacity, 1e-6f)
        assertFalse(h.state.flaking)
    }

    @Test
    fun `set stone lands ready with configured parts`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(9))
        assertEquals(Inkslate2Stage.Ready, h.stage)
        assertEquals(9, h.state.spec.stoneParts)
    }

    @Test
    fun `full stone and full glue computes full opacity`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(18))
        h.dispatch(Inkslate2Event.SetGlue(1f))
        assertEquals(1f, h.state.opacity, 1e-6f)
        assertEquals(Inkslate2Stage.Ready, h.stage)
    }

    @Test
    fun `zero stone and zero glue computes zero opacity`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(0))
        h.dispatch(Inkslate2Event.SetGlue(0f))
        assertEquals(0f, h.state.opacity, 1e-6f)
    }

    @Test
    fun `nine stone and half glue computes half opacity`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(9))
        h.dispatch(Inkslate2Event.SetGlue(0.5f))
        assertEquals(0.5f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `glue below fifteen hundredths marks flaking`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(0.1f))
        assertTrue(h.state.flaking)
        assertEquals(1, h.stats.flakingCount)
        assertEquals(Inkslate2Stage.Degraded, h.stage)
        assertEquals(Inkslate2Mark.FLAKING, h.lastMark)
    }

    @Test
    fun `glue at fifteen hundredths stays not flaking`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(0.15f))
        assertFalse(h.state.flaking)
        assertEquals(0, h.stats.flakingCount)
    }

    @Test
    fun `stone below zero and above eighteen both clamp`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(-3))
        assertEquals(0, h.state.spec.stoneParts)
        h.dispatch(Inkslate2Event.SetStone(20))
        assertEquals(18, h.state.spec.stoneParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkslate2Stage.Degraded, h.stage)
    }

    @Test
    fun `glue below zero and above one both clamp`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueRatio, 1e-6f)
        h.dispatch(Inkslate2Event.SetGlue(1.3f))
        assertEquals(1f, h.state.spec.glueRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `glue before stone is rejected and stays empty`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetGlue(0.3f))
        assertEquals(Inkslate2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkslate2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `non finite NaN glue fails the host`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(Float.NaN))
        assertEquals(Inkslate2Stage.Failed, h.stage)
        assertEquals(Inkslate2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `positive infinite glue fails the host`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals(Inkslate2Stage.Failed, h.stage)
        assertEquals(Inkslate2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `negative infinite glue fails the host`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(Float.NEGATIVE_INFINITY))
        assertEquals(Inkslate2Stage.Failed, h.stage)
        assertEquals(Inkslate2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(Float.NaN))
        h.dispatch(Inkslate2Event.SetStone(12))
        assertEquals(Inkslate2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkslate2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same stone and glue are idempotent`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(9))
        h.dispatch(Inkslate2Event.SetGlue(0.5f))
        h.dispatch(Inkslate2Event.SetStone(9))
        h.dispatch(Inkslate2Event.SetGlue(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(-3))
        h.dispatch(Inkslate2Event.SetGlue(1.3f))
        h.dispatch(Inkslate2Event.Reset)
        assertEquals(Inkslate2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.stoneParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkslate2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names glue field`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names glue field 用例应产出 reason" }
        assertTrue(reason.contains("胶比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(Float.POSITIVE_INFINITY))
        h.dispatch(Inkslate2Event.Reset)
        assertEquals(Inkslate2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkslate2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second stone dispatch does not double count flaking`() {
        val h = Inkslate2Host()
        h.dispatch(Inkslate2Event.SetStone(10))
        h.dispatch(Inkslate2Event.SetGlue(0.1f))
        assertEquals(1, h.stats.flakingCount)
        h.dispatch(Inkslate2Event.SetStone(12))
        assertEquals(1, h.stats.flakingCount)
    }
}
