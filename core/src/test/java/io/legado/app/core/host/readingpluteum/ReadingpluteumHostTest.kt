package io.legado.app.core.host.readingpluteum

import io.legado.app.core.host.readingpluteum.ReadingpluteumEvent
import io.legado.app.core.host.readingpluteum.ReadingpluteumHost
import io.legado.app.core.host.readingpluteum.ReadingpluteumMark
import io.legado.app.core.host.readingpluteum.ReadingpluteumStage
import io.legado.app.core.host.readingpluteum.ReadingpluteumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架隔板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpluteumHostTest {

    @Test
    fun `fresh host starts empty with zero support and not thin`() {
        val h = ReadingpluteumHost()
        assertEquals(ReadingpluteumStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 1e-6f)
        assertFalse(h.state.thin)
    }

    @Test
    fun `set depth lands ready with configured depth`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        assertEquals(ReadingpluteumStage.Ready, h.stage)
        assertEquals(300, h.state.spec.depthMm)
    }

    @Test
    fun `shallow depth and thick board computes full support`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(150))
        h.dispatch(ReadingpluteumEvent.SetBoard(40))
        assertEquals(1f, h.state.support, 1e-6f)
        assertEquals(ReadingpluteumStage.Ready, h.stage)
    }

    @Test
    fun `deepest depth and thinnest board computes minimal support`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(600))
        h.dispatch(ReadingpluteumEvent.SetBoard(8))
        assertEquals(0.12f, h.state.support, 1e-6f)
    }

    @Test
    fun `mid depth and mid board computes half support`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(375))
        h.dispatch(ReadingpluteumEvent.SetBoard(24))
        assertEquals(0.56f, h.state.support, 1e-6f)
    }

    @Test
    fun `depth below one fifty and above six hundred both clamp`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(100))
        assertEquals(150, h.state.spec.depthMm)
        h.dispatch(ReadingpluteumEvent.SetDepth(700))
        assertEquals(600, h.state.spec.depthMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingpluteumStage.Degraded, h.stage)
    }

    @Test
    fun `board below eight and above forty both clamp`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(5))
        assertEquals(8, h.state.spec.boardMm)
        h.dispatch(ReadingpluteumEvent.SetBoard(45))
        assertEquals(40, h.state.spec.boardMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `board thirteen marks thin and counts`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(13))
        assertTrue(h.state.thin)
        assertEquals(1, h.stats.thinCount)
        assertEquals(ReadingpluteumStage.Degraded, h.stage)
        assertEquals(ReadingpluteumMark.THIN, h.lastMark)
    }

    @Test
    fun `depth reseat after thin does not double count thin`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(13))
        assertEquals(1, h.stats.thinCount)
        // 进深重设：过薄持续，计数不再增加。
        h.dispatch(ReadingpluteumEvent.SetDepth(280))
        assertEquals(1, h.stats.thinCount)
        assertTrue(h.state.thin)
    }

    @Test
    fun `board fourteen stays not thin`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(14))
        assertFalse(h.state.thin)
        assertEquals(0, h.stats.thinCount)
    }

    @Test
    fun `repeated same depth is idempotent and state unchanged`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(24))
        val before = h.state.support
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingpluteumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.support, 1e-6f)
        assertEquals(300, h.state.spec.depthMm)
    }

    @Test
    fun `repeated same board is idempotent`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(24))
        h.dispatch(ReadingpluteumEvent.SetBoard(24))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(24, h.state.spec.boardMm)
    }

    @Test
    fun `board before depth is rejected and stays empty`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetBoard(24))
        assertEquals(ReadingpluteumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpluteumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(100))
        h.dispatch(ReadingpluteumEvent.SetBoard(45))
        h.dispatch(ReadingpluteumEvent.Reset)
        assertEquals(ReadingpluteumStage.Empty, h.stage)
        assertEquals(150, h.state.spec.depthMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(100))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingpluteumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设进深 + 设板厚两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(300))
        h.dispatch(ReadingpluteumEvent.SetBoard(24))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设进深下限 150、板厚未设取 8，承托 = (600-150)/450×0.4 + 8/40×0.6 = 0.52。
    @Test
    fun `depth only blends minimum board part`() {
        val h = ReadingpluteumHost()
        h.dispatch(ReadingpluteumEvent.SetDepth(150))
        assertEquals(0.52f, h.state.support, 1e-4f)
    }
}
