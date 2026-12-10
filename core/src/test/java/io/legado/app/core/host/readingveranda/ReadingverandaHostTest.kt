package io.legado.app.core.host.readingveranda

import io.legado.app.core.host.readingveranda.ReadingverandaEvent
import io.legado.app.core.host.readingveranda.ReadingverandaHost
import io.legado.app.core.host.readingveranda.ReadingverandaMark
import io.legado.app.core.host.readingveranda.ReadingverandaStage
import io.legado.app.core.host.readingveranda.ReadingverandaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读游廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingverandaHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingverandaHost()
        assertEquals(ReadingverandaStage.Empty, h.stage)
        assertEquals(0f, h.state.breezeBlock, 1e-4f)
        assertFalse(h.state.sheltered)
    }

    @Test
    fun `set depth and rail yields ready block zero two four`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        assertEquals(ReadingverandaStage.Ready, h.stage)
        assertEquals(0.24f, h.state.breezeBlock, 1e-4f)
        assertFalse(h.state.sheltered)
    }

    @Test
    fun `breeze block caps at one`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(400f))
        h.dispatch(ReadingverandaEvent.SetRail(400f))
        assertEquals(1.0f, h.state.breezeBlock, 1e-4f)
    }

    @Test
    fun `depth below min and above max are clamped and degraded`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(100f))
        assertEquals(400f, h.state.spec.verandaDepthDp, 1e-4f)
        h.dispatch(ReadingverandaEvent.SetDepth(1700f))
        assertEquals(1600f, h.state.spec.verandaDepthDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingverandaStage.Degraded, h.stage)
    }

    @Test
    fun `rail below min and above max are clamped and degraded`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        h.dispatch(ReadingverandaEvent.SetRail(50f))
        assertEquals(80f, h.state.spec.railHeightDp, 1e-4f)
        h.dispatch(ReadingverandaEvent.SetRail(420f))
        assertEquals(400f, h.state.spec.railHeightDp, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingverandaStage.Degraded, h.stage)
    }

    @Test
    fun `high block shelters reader and degrades`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(400f))
        h.dispatch(ReadingverandaEvent.SetRail(400f))
        assertTrue(h.state.sheltered)
        assertEquals(1, h.stats.shelteredCount)
        assertEquals(ReadingverandaMark.SHELTERED, h.lastMark)
        assertEquals(ReadingverandaStage.Degraded, h.stage)
    }

    @Test
    fun `shelter boundary excludes exactly zero six block`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(800f))
        h.dispatch(ReadingverandaEvent.SetRail(400f))
        assertEquals(0.6f, h.state.breezeBlock, 1e-4f)
        assertFalse(h.state.sheltered)
    }

    @Test
    fun `repeated identical depth is idempotent`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingverandaMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical rail is idempotent`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingverandaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting rail before depth stays empty`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        assertEquals(ReadingverandaStage.Empty, h.stage)
        assertEquals(200f, h.state.spec.railHeightDp, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        h.dispatch(ReadingverandaEvent.Reset)
        assertEquals(ReadingverandaStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingverandaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingverandaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite rail enters failed`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetRail(Float.NaN))
        assertEquals(ReadingverandaStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1700f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingverandaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        h.dispatch(ReadingverandaEvent.SetRail(200f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位廊深 1000、栏杆未设取 0，挡风度 = 0/1000×1.2 = 0，不避风。
    @Test
    fun `depth only blends zero rail part`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(1000f))
        assertEquals(0f, h.state.breezeBlock, 1e-4f)
        assertFalse(h.state.sheltered)
    }

    @Test
    fun `shelter persists across second legal submit and counts once`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(400f))
        h.dispatch(ReadingverandaEvent.SetRail(400f))
        assertTrue(h.state.sheltered)
        h.dispatch(ReadingverandaEvent.SetDepth(600f))
        assertTrue(h.state.sheltered)
        assertEquals(1, h.stats.shelteredCount)
    }

    @Test
    fun `shelter re-entry after clear counts a second transition`() {
        val h = ReadingverandaHost()
        h.dispatch(ReadingverandaEvent.SetDepth(400f))
        h.dispatch(ReadingverandaEvent.SetRail(400f))
        h.dispatch(ReadingverandaEvent.SetDepth(800f))
        assertFalse(h.state.sheltered)
        h.dispatch(ReadingverandaEvent.SetDepth(400f))
        assertTrue(h.state.sheltered)
        assertEquals(2, h.stats.shelteredCount)
    }
}
