package io.legado.app.core.host.readingfauces

import io.legado.app.core.host.readingfauces.ReadingfaucesEvent
import io.legado.app.core.host.readingfauces.ReadingfaucesHost
import io.legado.app.core.host.readingfauces.ReadingfaucesMark
import io.legado.app.core.host.readingfauces.ReadingfaucesStage
import io.legado.app.core.host.readingfauces.ReadingfaucesStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 门厅过道状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingfaucesHostTest {

    @Test
    fun `fresh host starts empty with zero transition and no congestion`() {
        val h = ReadingfaucesHost()
        assertEquals(ReadingfaucesStage.Empty, h.stage)
        assertEquals(0f, h.state.transition, 1e-4f)
        assertFalse(h.state.congested)
    }

    @Test
    fun `set depth seeds condition and leaves host non empty`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        assertTrue(h.stage != ReadingfaucesStage.Empty)
        assertEquals(3000, h.state.spec.passageDepthMm)
    }

    @Test
    fun `moderate depth and niches land ready without congestion`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        // 3000/6000×0.6 = 0.3；3/6×0.4 = 0.2；过渡 = 0.5，不判拥堵。
        assertEquals(0.5f, h.state.transition, 1e-4f)
        assertFalse(h.state.congested)
        assertEquals(ReadingfaucesStage.Ready, h.stage)
    }

    @Test
    fun `transition blends depth and niche parts`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(1500))
        h.dispatch(ReadingfaucesEvent.SetNiches(1))
        // 1500/6000×0.6 = 0.15；1/6×0.4 ≈ 0.0667；过渡 ≈ 0.2167。
        assertEquals(0.2167f, h.state.transition, 1e-4f)
    }

    @Test
    fun `full depth and niches cap transition at one`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(6000))
        h.dispatch(ReadingfaucesEvent.SetNiches(6))
        assertEquals(1f, h.state.transition, 1e-4f)
    }

    @Test
    fun `depth below six hundred clamps to six hundred and counts clamped`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(100))
        assertEquals(600, h.state.spec.passageDepthMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingfaucesMark.CLAMPED, h.lastMark)
        assertEquals(ReadingfaucesStage.Degraded, h.stage)
    }

    @Test
    fun `depth above six thousand clamps to six thousand`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(9000))
        assertEquals(6000, h.state.spec.passageDepthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `niches below zero clamps to zero`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(-2))
        assertEquals(0, h.state.spec.sideNicheCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingfaucesMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `niches above six clamps to six`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(9))
        assertEquals(6, h.state.spec.sideNicheCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `niches above four is flagged congested`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(5))
        assertTrue(h.state.congested)
        assertEquals(1, h.stats.congestedCount)
        assertEquals(ReadingfaucesMark.CONGESTED, h.lastMark)
        assertEquals(ReadingfaucesStage.Degraded, h.stage)
    }

    @Test
    fun `niches exactly four does not congest`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(4))
        assertFalse(h.state.congested)
        assertEquals(0, h.stats.congestedCount)
    }

    @Test
    fun `repeating same depth and niches is idempotent`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingfaucesMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.transition, 1e-4f)
    }

    @Test
    fun `niches before depth is rejected and stays empty`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        assertEquals(ReadingfaucesStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingfaucesMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        h.dispatch(ReadingfaucesEvent.Reset)
        assertEquals(ReadingfaucesStage.Empty, h.stage)
        assertEquals(0f, h.state.transition, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(9000))
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        assertEquals(ReadingfaucesStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(9000))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingfaucesStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设进深 + 设侧龛两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设进深 6000、侧龛未设取 0，过渡 = 6000/6000×0.6 + 0/6×0.4 = 0.6，不拥堵。
    @Test
    fun `depth only blends zero niche part`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(6000))
        assertEquals(0.6f, h.state.transition, 1e-4f)
        assertFalse(h.state.congested)
    }

    @Test
    fun `second depth dispatch does not double count congested`() {
        val h = ReadingfaucesHost()
        h.dispatch(ReadingfaucesEvent.SetDepth(3000))
        h.dispatch(ReadingfaucesEvent.SetNiches(5))
        assertEquals(1, h.stats.congestedCount)
        h.dispatch(ReadingfaucesEvent.SetDepth(2000))
        assertEquals(1, h.stats.congestedCount)
    }
}
