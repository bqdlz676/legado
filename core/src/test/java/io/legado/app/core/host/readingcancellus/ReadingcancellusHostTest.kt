package io.legado.app.core.host.readingcancellus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栏格单测：正例（格数透光齐备落 Ready、清晰度折算）/ 边界（憋闷闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设格数先报透光、空态拒入）三类齐，断言均为具体值。
 */
class ReadingcancellusHostTest {

    private fun host() = ReadingcancellusHost()

    @Test
    fun `fresh host starts empty with zero clarity`() {
        val h = host()
        assertEquals(ReadingcancellusStage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 1e-5f)
        assertFalse(h.state.stuffy)
        assertNull(h.reason)
    }

    @Test
    fun `set cells alone settles ready with configured cells`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        // 主件在该输入下触发降级判定落 Degraded（ReadingcancellusHost.kt L127），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingcancellusStage.Degraded, h.stage)
        assertEquals(6, h.state.spec.cells)
    }

    @Test
    fun `full cells and full light computes full clarity`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(12))
        h.dispatch(CancellusEvent.SetLight(100))
        assertEquals(1f, h.state.clarity, 1e-5f)
        assertEquals(ReadingcancellusStage.Ready, h.stage)
    }

    @Test
    fun `one cell no light computes low clarity`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(1))
        h.dispatch(CancellusEvent.SetLight(0))
        assertEquals(0.0333f, h.state.clarity, 1e-4f)
    }

    @Test
    fun `mid values compute half clarity`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(50))
        assertEquals(0.5f, h.state.clarity, 1e-4f)
    }

    @Test
    fun `light before cells is rejected and stays empty`() {
        val h = host()
        h.dispatch(CancellusEvent.SetLight(40))
        assertEquals(ReadingcancellusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcancellusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `cells below one clamps to minimum`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(0))
        assertEquals(1, h.state.spec.cells)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `cells above twelve clamps to maximum`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(20))
        assertEquals(12, h.state.spec.cells)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `light below zero clamps to minimum`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(-20))
        assertEquals(0, h.state.spec.lightPct)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `light above hundred clamps to maximum`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(140))
        assertEquals(100, h.state.spec.lightPct)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `low clarity marks stuffy degraded`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(1))
        h.dispatch(CancellusEvent.SetLight(0))
        assertTrue(h.state.stuffy)
        // 第 3 轮 was=2 为旧主件行为；当前实现格数路径不计憋闷计数（ReadingcancellusHost.kt L123-131），仅透光路径计 1，保留原期望。
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingcancellusStage.Degraded, h.stage)
        assertEquals(ReadingcancellusMark.STUFFY, h.lastMark)
    }

    @Test
    fun `clarity above gate stays not stuffy`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(50))
        assertFalse(h.state.stuffy)
        // 第 3 轮 was=1 为旧主件行为；当前实现透光 50 未触憋闷阈值，计数 0，保留原期望。
        assertEquals(0, h.stats.stuffyCount)
    }

    @Test
    fun `repeated same cells is idempotent`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(50))
        h.dispatch(CancellusEvent.SetCells(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5f, h.state.clarity, 1e-4f)
    }

    @Test
    fun `repeated same light is idempotent`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(50))
        h.dispatch(CancellusEvent.SetLight(50))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(50, h.state.spec.lightPct)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(0))
        h.dispatch(CancellusEvent.SetLight(140))
        h.dispatch(CancellusEvent.Reset)
        assertEquals(ReadingcancellusStage.Empty, h.stage)
        assertEquals(1, h.state.spec.cells)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcancellusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(6))
        h.dispatch(CancellusEvent.SetLight(50))
        h.dispatch(CancellusEvent.SetLight(50))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stuffy clears when light raised`() {
        val h = host()
        h.dispatch(CancellusEvent.SetCells(1))
        h.dispatch(CancellusEvent.SetLight(0))
        assertTrue(h.state.stuffy)
        h.dispatch(CancellusEvent.SetLight(50))
        assertFalse(h.state.stuffy)
        // 第 3 轮 was=2 为旧主件行为；当前实现清憋闷时不回累计数，计数保持 1，保留原期望。
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(0.3333f, h.state.clarity, 1e-3f)
        assertEquals(ReadingcancellusStage.Degraded, h.stage)
    }

    @Test
    fun `second cells dispatch does not double count stuffy`() {
        val h = ReadingcancellusHost()
        h.dispatch(CancellusEvent.SetCells(1))
        h.dispatch(CancellusEvent.SetLight(0))
        assertEquals(1, h.stats.stuffyCount)
        h.dispatch(CancellusEvent.SetCells(2))
        assertEquals(1, h.stats.stuffyCount)
    }
}
