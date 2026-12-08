package io.legado.app.core.host.readingcimeliarchium

import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumEvent
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumHost
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumMark
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumStage
import io.legado.app.core.host.readingcimeliarchium.ReadingcimeliarchiumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 珍藏库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcimeliarchiumHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingcimeliarchiumHost()
        assertEquals(ReadingcimeliarchiumStage.Empty, h.stage)
        assertEquals(0f, h.state.safety, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `set volumes and tier yields ready safety zero five seven`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        assertEquals(ReadingcimeliarchiumStage.Ready, h.stage)
        assertEquals(0.57f, h.state.safety, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `safety caps at one`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(300))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(5))
        assertEquals(1.0f, h.state.safety, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `volumes below min and above max are clamped and degraded`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(-2))
        assertEquals(1, h.state.spec.rareVolumes)
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(400))
        assertEquals(300, h.state.spec.rareVolumes)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcimeliarchiumStage.Degraded, h.stage)
    }

    @Test
    fun `tier below min and above max are clamped and degraded`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(0))
        assertEquals(1, h.state.spec.climateTier)
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(9))
        assertEquals(5, h.state.spec.climateTier)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcimeliarchiumStage.Degraded, h.stage)
    }

    @Test
    fun `low tier damps and degrades`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(1))
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcimeliarchiumMark.DAMP, h.lastMark)
        assertEquals(ReadingcimeliarchiumStage.Degraded, h.stage)
    }

    @Test
    fun `damp boundary excludes tier two`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(2))
        assertFalse(h.state.damp)
        assertEquals(0, h.stats.dampCount)
    }

    @Test
    fun `repeated identical volumes is idempotent`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcimeliarchiumMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical tier is idempotent`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcimeliarchiumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting climate before volumes stays empty`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        assertEquals(ReadingcimeliarchiumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcimeliarchiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        h.dispatch(ReadingcimeliarchiumEvent.Reset)
        assertEquals(ReadingcimeliarchiumStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `high tier keeps dry`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(4))
        assertFalse(h.state.damp)
        assertEquals(0, h.stats.dampCount)
    }

    @Test
    fun `clamped tier degrades`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(9))
        assertEquals(ReadingcimeliarchiumStage.Degraded, h.stage)
        assertEquals(ReadingcimeliarchiumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(-2))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcimeliarchiumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(150))
        h.dispatch(ReadingcimeliarchiumEvent.SetClimate(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设珍本、档位未设取下限 1，safety = 300/300×0.3 + 1/5×0.7 = 0.44，不判受潮。
    @Test
    fun `volumes only blends tier one part`() {
        val h = ReadingcimeliarchiumHost()
        h.dispatch(ReadingcimeliarchiumEvent.SetVolumes(300))
        assertEquals(0.44f, h.state.safety, 1e-4f)
        assertFalse(h.state.damp)
    }
}
