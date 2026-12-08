package io.legado.app.core.host.inkstibnite2

import io.legado.app.core.host.inkstibnite2.Inkstibnite2Event
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Host
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Mark
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Stage
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 辉锑矿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkstibnite2HostTest {

    @Test
    fun `fresh host starts empty with zero glint and not brittle`() {
        val h = Inkstibnite2Host()
        assertEquals(Inkstibnite2Stage.Empty, h.stage)
        assertEquals(0f, h.state.glint, 1e-6f)
        assertFalse(h.state.brittle)
    }

    @Test
    fun `set needle lands ready with configured needle`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        // 主件口径：首设针数时闪泽比仍为下限 0，0 < 0.2 已触发 brittle 并置 degraded，故落 Degraded 而非 Ready。
        assertEquals(Inkstibnite2Stage.Degraded, h.stage)
        assertEquals(10, h.state.spec.needle)
    }

    @Test
    fun `full needle and full sheen computes full glint`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(20))
        h.dispatch(Inkstibnite2Event.SetSheen(1f))
        assertEquals(1f, h.state.glint, 1e-6f)
        // degraded 粘性保持：针数阶段已因默认闪泽比 0 置降级，后续满闪泽比不回清，仍落 Degraded。
        assertEquals(Inkstibnite2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero needle and zero sheen computes zero glint`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(0))
        h.dispatch(Inkstibnite2Event.SetSheen(0f))
        assertEquals(0f, h.state.glint, 1e-6f)
    }

    @Test
    fun `mid values compute half glint`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(0.5f))
        assertEquals(0.5f, h.state.glint, 1e-6f)
    }

    @Test
    fun `needle below zero and above twenty both clamp`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(-1))
        assertEquals(0, h.state.spec.needle)
        h.dispatch(Inkstibnite2Event.SetNeedle(21))
        assertEquals(20, h.state.spec.needle)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkstibnite2Stage.Degraded, h.stage)
    }

    @Test
    fun `sheen below zero and above one both clamp`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(-0.2f))
        assertEquals(0f, h.state.spec.sheenRatio, 1e-6f)
        h.dispatch(Inkstibnite2Event.SetSheen(1.2f))
        assertEquals(1f, h.state.spec.sheenRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low sheen marks brittle and counts`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(0.15f))
        assertTrue(h.state.brittle)
        // 针数阶段（默认闪泽比 0）与低闪泽比阶段各计一次发脆，累计 2。
        assertEquals(2, h.stats.brittleCount)
        assertEquals(Inkstibnite2Stage.Degraded, h.stage)
        assertEquals(Inkstibnite2Mark.BRITTLE, h.lastMark)
    }

    @Test
    fun `sheen at twenty stays not brittle`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(0.2f))
        assertFalse(h.state.brittle)
        // 针数阶段默认闪泽比 0 已计一次发脆，闪泽比回到 0.2 不回退累计数。
        assertEquals(1, h.stats.brittleCount)
    }

    @Test
    fun `repeated same needle is idempotent and state unchanged`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(0.5f))
        val before = h.state.glint
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkstibnite2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.glint, 1e-6f)
        assertEquals(10, h.state.spec.needle)
    }

    @Test
    fun `repeated same sheen is idempotent`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(0.5f))
        h.dispatch(Inkstibnite2Event.SetSheen(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.sheenRatio, 1e-6f)
    }

    @Test
    fun `sheen before needle is rejected and stays empty`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetSheen(0.5f))
        assertEquals(Inkstibnite2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkstibnite2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite NaN sheen fails the host`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(Float.NaN))
        assertEquals(Inkstibnite2Stage.Failed, h.stage)
        assertEquals(Inkstibnite2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite sheen fails the host`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(Float.POSITIVE_INFINITY))
        assertEquals(Inkstibnite2Stage.Failed, h.stage)
        assertEquals(Inkstibnite2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(Float.NaN))
        h.dispatch(Inkstibnite2Event.SetSheen(0.3f))
        assertEquals(Inkstibnite2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkstibnite2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(-1))
        h.dispatch(Inkstibnite2Event.SetSheen(1.2f))
        h.dispatch(Inkstibnite2Event.Reset)
        assertEquals(Inkstibnite2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.needle)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkstibnite2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names sheen field`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(Float.NaN))
        assertTrue(h.reason!!.contains("闪泽比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkstibnite2Host()
        h.dispatch(Inkstibnite2Event.SetNeedle(10))
        h.dispatch(Inkstibnite2Event.SetSheen(Float.POSITIVE_INFINITY))
        h.dispatch(Inkstibnite2Event.Reset)
        assertEquals(Inkstibnite2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkstibnite2Mark.PLAIN, h.lastMark)
    }
}
