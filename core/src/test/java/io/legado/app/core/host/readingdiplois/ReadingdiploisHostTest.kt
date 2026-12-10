package io.legado.app.core.host.readingdiplois

import io.legado.app.core.host.readingdiplois.ReadingdiploisEvent
import io.legado.app.core.host.readingdiplois.ReadingdiploisHost
import io.legado.app.core.host.readingdiplois.ReadingdiploisMark
import io.legado.app.core.host.readingdiplois.ReadingdiploisStage
import io.legado.app.core.host.readingdiplois.ReadingdiploisStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双层架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingdiploisHostTest {

    @Test
    fun `fresh host starts empty with zero access and not cramped`() {
        val h = ReadingdiploisHost()
        assertEquals(ReadingdiploisStage.Empty, h.stage)
        assertEquals(0f, h.state.access, 1e-6f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `full rail and one tier computes full access`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(1))
        h.dispatch(ReadingdiploisEvent.SetRail(2000))
        assertEquals(1f, h.state.access, 1e-6f)
        // 依主件 KDoc 判据⑥：Degraded 仅在发生 clamped / cramped 时落；层数 1、架宽 2000 均在界内且不局促，落 Ready。
        assertEquals(ReadingdiploisStage.Ready, h.stage)
    }

    @Test
    fun `narrowest rail and eight tiers computes low access`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(8))
        h.dispatch(ReadingdiploisEvent.SetRail(400))
        assertEquals(0.13f, h.state.access, 1e-3f)
    }

    @Test
    fun `mid rail and four tiers computes mid access`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(1200))
        assertEquals(0.59f, h.state.access, 1e-3f)
    }

    @Test
    fun `rail five hundred marks cramped and counts`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(500))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ReadingdiploisMark.CRAMPED, h.lastMark)
        assertEquals(ReadingdiploisStage.Degraded, h.stage)
    }

    @Test
    fun `rail six hundred stays not cramped`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(600))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `tiers below one clamps to one`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(0))
        assertEquals(1, h.state.spec.tiers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingdiploisMark.CLAMPED, h.lastMark)
        assertEquals(ReadingdiploisStage.Degraded, h.stage)
    }

    @Test
    fun `tiers above eight clamps to eight`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(12))
        assertEquals(8, h.state.spec.tiers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rail below four hundred clamps to four hundred`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(120))
        assertEquals(400, h.state.spec.railMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rail above two thousand clamps to two thousand`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(2600))
        assertEquals(2000, h.state.spec.railMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting rail before tiers stays empty and rejected`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetRail(1200))
        assertEquals(ReadingdiploisStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingdiploisMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical tiers is idempotent`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(1200))
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingdiploisMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical rail is idempotent`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(1200))
        h.dispatch(ReadingdiploisEvent.SetRail(1200))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingdiploisMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(0))
        h.dispatch(ReadingdiploisEvent.SetRail(2600))
        h.dispatch(ReadingdiploisEvent.Reset)
        assertEquals(ReadingdiploisStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(12))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingdiploisStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设层数 + 设架宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(1200))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设层数 1、架宽未设取下限 400，可达度 = 400/2000×0.65 + (8−1)/7×0.35 = 0.48。
    @Test
    fun `tiers only blends default rail part`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(1))
        assertEquals(0.48f, h.state.access, 1e-6f)
    }

    // 局促状态延续到层数事件时，层数事件只回读标记，不二次累计局促计数。
    @Test
    fun `remaining cramped on tiers event does not increment count again`() {
        val h = ReadingdiploisHost()
        h.dispatch(ReadingdiploisEvent.SetTiers(4))
        h.dispatch(ReadingdiploisEvent.SetRail(500))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        h.dispatch(ReadingdiploisEvent.SetTiers(5))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }
}
