package io.legado.app.core.host.woodgrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 年轮纹理单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：每轮宽 = 本宽 整除 年轮数；每轮宽 < 4 判过密；建议本宽 = 年轮数 × 6。
 */
class WoodgrainHostTest {

    private fun host() = WoodgrainHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.perRing)
        assertFalse(h.state.dense)
        assertEquals(WoodgrainStage.Empty, h.stage)
        assertEquals(WoodgrainMark.PLAIN, h.lastMark)
    }

    @Test
    fun `even grain yields ready face`() {
        val h = host()
        h.grain(rings = 5, boardWidth = 30, nowMs = 0L)
        assertEquals(6, h.state.perRing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.dense)
        assertEquals(30, h.state.suggestedWidth)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WoodgrainStage.Ready, h.stage)
    }

    @Test
    fun `dense grain degrades`() {
        val h = host()
        h.grain(rings = 10, boardWidth = 30, nowMs = 0L)
        assertEquals(3, h.state.perRing)
        assertEquals(0, h.state.remainder)
        assertTrue(h.state.dense)
        assertEquals(60, h.state.suggestedWidth)
        assertEquals("woodgrain.dense", h.state.copyKey)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WoodgrainStage.Degraded, h.stage)
    }

    @Test
    fun `division remainder kept concrete`() {
        val h = host()
        h.grain(rings = 4, boardWidth = 30, nowMs = 0L)
        assertEquals(7, h.state.perRing)
        assertEquals(2, h.state.remainder)
        assertFalse(h.state.dense)
    }

    @Test
    fun `zero rings lands empty placeholder`() {
        val h = host()
        h.grain(rings = 0, boardWidth = 30, nowMs = 0L)
        assertEquals(0, h.state.perRing)
        assertEquals("woodgrain.rings_zero", h.state.copyKey)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(WoodgrainStage.Empty, h.stage)
    }

    @Test
    fun `negative rings fails invalid`() {
        val h = host()
        h.grain(rings = -1, boardWidth = 30, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WoodgrainMark.INVALID, h.lastMark)
        assertEquals("negative-rings", h.lastHint)
        assertEquals(WoodgrainStage.Failed, h.stage)
    }

    @Test
    fun `zero board width fails invalid`() {
        val h = host()
        h.grain(rings = 5, boardWidth = 0, nowMs = 0L)
        assertEquals(WoodgrainMark.INVALID, h.lastMark)
        assertEquals("non-positive-board", h.lastHint)
        assertEquals(WoodgrainStage.Failed, h.stage)
    }

    @Test
    fun `negative board width fails invalid`() {
        val h = host()
        h.grain(rings = 5, boardWidth = -5, nowMs = 0L)
        assertEquals(WoodgrainMark.INVALID, h.lastMark)
        assertEquals(WoodgrainStage.Failed, h.stage)
        assertEquals("board width must be positive", h.reason)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.grain(rings = 5, boardWidth = 30, nowMs = -1L)
        assertEquals(WoodgrainMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WoodgrainStage.Failed, h.stage)
    }

    @Test
    fun `per ring four is not dense`() {
        val h = host()
        h.grain(rings = 5, boardWidth = 20, nowMs = 0L)
        assertEquals(4, h.state.perRing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.dense)
        assertEquals("woodgrain.even", h.state.copyKey)
    }

    @Test
    fun `per ring three is dense`() {
        val h = host()
        h.grain(rings = 6, boardWidth = 20, nowMs = 0L)
        assertEquals(3, h.state.perRing)
        assertEquals(2, h.state.remainder)
        assertTrue(h.state.dense)
    }

    @Test
    fun `suggested width follows baseline pitch`() {
        val h = host()
        h.grain(rings = 5, boardWidth = 12, nowMs = 0L)
        assertEquals(2, h.state.perRing)
        assertTrue(h.state.dense)
        assertEquals(30, h.state.suggestedWidth)
    }

    @Test
    fun `remainder for uneven split`() {
        val h = host()
        h.grain(rings = 3, boardWidth = 20, nowMs = 0L)
        assertEquals(6, h.state.perRing)
        assertEquals(2, h.state.remainder)
        assertFalse(h.state.dense)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:48）；走公开 grain 绕过 dispatch 不计 eventTotal，故改走 Grain 事件。
        h.dispatch(WoodgrainEvent.Grain(rings = 5, boardWidth = 30, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `grain event through dispatch`() {
        val h = host()
        h.dispatch(WoodgrainEvent.Grain(rings = 5, boardWidth = 30, nowMs = 12L))
        assertEquals(6, h.state.perRing)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(WoodgrainStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.grain(rings = 5, boardWidth = 30, nowMs = 0L)
        h.dispatch(WoodgrainEvent.Reset)
        assertEquals(0, h.state.perRing)
        assertEquals(WoodgrainStage.Empty, h.stage)
        // onReset 仅复位面孔/阶段，累计统计留存不清零；就绪路径 finishedCount=1（Host.kt:112,133）。
        assertEquals(1, h.stats.finishedCount)
    }
}
