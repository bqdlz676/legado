package io.legado.app.core.host.readingchartophylacium

import io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumEvent
import io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumHost
import io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumMark
import io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumStage
import io.legado.app.core.host.readingchartophylacium.ReadingchartophylaciumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文书库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingchartophylaciumHostTest {

    @Test
    fun `fresh host starts empty with zero retrieval and no missing`() {
        val h = ReadingchartophylaciumHost()
        assertEquals(ReadingchartophylaciumStage.Empty, h.stage)
        assertEquals(0f, h.state.retrieval, 1e-4f)
        assertFalse(h.state.missing)
    }

    @Test
    fun `set capsae seeds condition and leaves host non empty`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        assertTrue(h.stage != ReadingchartophylaciumStage.Empty)
        assertEquals(120, h.state.spec.capsae)
    }

    @Test
    fun `full capsae and depth land ready without missing`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(240))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(6))
        // 240/240×0.4 + 6/6×0.6 = 0.4 + 0.6 = 1.0；深度 6 不小于 2，不遗漏。
        assertEquals(1.0f, h.state.retrieval, 1e-4f)
        assertFalse(h.state.missing)
        assertEquals(ReadingchartophylaciumStage.Ready, h.stage)
    }

    @Test
    fun `retrieval blends capsae and depth parts`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(3))
        // 120/240×0.4 + 3/6×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.retrieval, 1e-4f)
    }

    @Test
    fun `capsae below one clamps to one and counts clamped`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(0))
        assertEquals(1, h.state.spec.capsae)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingchartophylaciumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingchartophylaciumStage.Degraded, h.stage)
    }

    @Test
    fun `capsae above two hundred forty clamps to two hundred forty`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(300))
        assertEquals(240, h.state.spec.capsae)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below one clamps to one`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(0))
        assertEquals(1, h.state.spec.catalogDepth)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingchartophylaciumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `depth above six clamps to six`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(9))
        assertEquals(6, h.state.spec.catalogDepth)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shallow depth is flagged missing`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(1))
        // 深度 1 < 2，判遗漏。
        assertTrue(h.state.missing)
        assertEquals(1, h.stats.missingCount)
        assertEquals(ReadingchartophylaciumMark.MISSING, h.lastMark)
        assertEquals(ReadingchartophylaciumStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly two does not miss`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(2))
        // 深度 2 不满足严格小于 2，不判遗漏。
        assertFalse(h.state.missing)
        assertEquals(0, h.stats.missingCount)
    }

    @Test
    fun `repeating same capsae and depth is idempotent`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(3))
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingchartophylaciumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.retrieval, 1e-4f)
    }

    @Test
    fun `depth before capsae is rejected and stays empty`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(3))
        assertEquals(ReadingchartophylaciumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingchartophylaciumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(3))
        h.dispatch(ReadingchartophylaciumEvent.Reset)
        assertEquals(ReadingchartophylaciumStage.Empty, h.stage)
        assertEquals(0f, h.state.retrieval, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(300))
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        assertEquals(ReadingchartophylaciumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(300))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(1))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(1))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["missingCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingchartophylaciumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        h.dispatch(ReadingchartophylaciumEvent.SetDepth(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设卷盒、深度未设，深度项取 0，retrieval 折算 120/240×0.4 = 0.2。
    @Test
    fun `capsae only blends depth zero part`() {
        val h = ReadingchartophylaciumHost()
        h.dispatch(ReadingchartophylaciumEvent.SetCapsae(120))
        assertEquals(0.2f, h.state.retrieval, 1e-4f)
        assertFalse(h.state.missing)
    }
}
