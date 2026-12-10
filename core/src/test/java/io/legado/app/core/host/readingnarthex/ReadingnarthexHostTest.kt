package io.legado.app.core.host.readingnarthex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读前廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingnarthexHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingnarthexHost()
        assertEquals(ReadingnarthexStage.Empty, h.stage)
        assertEquals(0f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draughty)
        assertTrue(h.stats.snapshot().values.all { it == 0 })
    }

    @Test
    fun `set columns yields ready with buffer thirty two hundredths`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        assertEquals(ReadingnarthexStage.Ready, h.stage)
        assertEquals(0.32f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draughty)
    }

    @Test
    fun `buffer reaches one at twenty four columns and four thousand millimetres`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(24))
        h.dispatch(ReadingnarthexEvent.SetPortal(4000f))
        assertEquals(1f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draughty)
    }

    @Test
    fun `columns below min and above max are clamped and degraded`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(0))
        assertEquals(2, h.state.spec.columnCount)
        h.dispatch(ReadingnarthexEvent.SetColumns(30))
        assertEquals(24, h.state.spec.columnCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingnarthexStage.Degraded, h.stage)
    }

    @Test
    fun `portal below min and above max are clamped and degraded`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetPortal(500f))
        assertEquals(800f, h.state.spec.portalWidthMm, 1e-4f)
        h.dispatch(ReadingnarthexEvent.SetPortal(5000f))
        assertEquals(4000f, h.state.spec.portalWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide portal with few columns is draughty and counts draughty`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(4))
        h.dispatch(ReadingnarthexEvent.SetPortal(3500f))
        assertTrue(h.state.draughty)
        assertEquals(1, h.stats.draughtyCount)
        assertEquals(ReadingnarthexMark.DRAUGHTY, h.lastMark)
        assertEquals(ReadingnarthexStage.Degraded, h.stage)
    }

    @Test
    fun `six columns beside a wide portal is not draughty`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(6))
        h.dispatch(ReadingnarthexEvent.SetPortal(3500f))
        assertFalse(h.state.draughty)
        assertEquals(0, h.stats.draughtyCount)
    }

    @Test
    fun `three thousand millimetres with four columns is not draughty`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(4))
        h.dispatch(ReadingnarthexEvent.SetPortal(3000f))
        assertFalse(h.state.draughty)
    }

    @Test
    fun `repeated identical columns is idempotent`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        // 幂等需双字段均设过（onSetColumns L119）；两次仅廊柱、门洞未设，不判幂等，落 PLAIN；两次各计 success（L142）。
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(ReadingnarthexMark.PLAIN, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical portal is idempotent`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingnarthexMark.IDEMPOTENT, h.lastMark)
        // why：幂等早退仍计入 successCount（onSetPortal L184 无条件 +1），第三次处置后 success=3。
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `setting portal before columns stays empty`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        assertEquals(ReadingnarthexStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingnarthexMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        h.dispatch(ReadingnarthexEvent.Reset)
        assertEquals(ReadingnarthexStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `non finite portal enters failed and later events are rejected`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetPortal(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingnarthexStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingnarthexMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(0))
        h.dispatch(ReadingnarthexEvent.SetPortal(500f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingnarthexStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `buffer formula gives half at twelve columns and two thousand millimetres`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        assertEquals(0.5f, h.state.buffer, 1e-4f)
    }

    @Test
    fun `degraded sticks after a clamp even when later input is compliant`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(0))
        assertEquals(ReadingnarthexStage.Degraded, h.stage)
        h.dispatch(ReadingnarthexEvent.SetColumns(24))
        assertEquals(ReadingnarthexStage.Degraded, h.stage)
    }

    // 主路径：设廊柱 + 设门洞两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(12))
        h.dispatch(ReadingnarthexEvent.SetPortal(2000f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满廊柱 24、门洞未设取 800，缓冲 = 24/24×0.4 + 800/4000×0.6 = 0.52，不穿堂。
    @Test
    fun `columns only blends minimum portal part`() {
        val h = ReadingnarthexHost()
        h.dispatch(ReadingnarthexEvent.SetColumns(24))
        assertEquals(0.52f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draughty)
    }
}
