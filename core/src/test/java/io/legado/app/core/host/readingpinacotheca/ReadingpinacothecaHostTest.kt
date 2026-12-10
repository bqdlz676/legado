package io.legado.app.core.host.readingpinacotheca

import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaEvent
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaHost
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaMark
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaStage
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读图画陈列廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpinacothecaHostTest {

    @Test
    fun `fresh host starts empty with zero circulation and no glare`() {
        val h = ReadingpinacothecaHost()
        assertEquals(ReadingpinacothecaStage.Empty, h.stage)
        assertEquals(0f, h.state.circulation, 1e-4f)
        assertFalse(h.state.glaring)
    }

    @Test
    fun `set frames seeds condition and leaves host non empty`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        assertTrue(h.stage != ReadingpinacothecaStage.Empty)
        assertEquals(60, h.state.spec.frameCount)
    }

    @Test
    fun `moderate frames and lights land ready without glare`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        // 60/120×0.5 + 4/8×0.5 = 0.25 + 0.25 = 0.5，顶灯 4 排不判眩光。
        assertEquals(0.5f, h.state.circulation, 1e-4f)
        assertFalse(h.state.glaring)
        assertEquals(ReadingpinacothecaStage.Ready, h.stage)
    }

    @Test
    fun `circulation blends frame and light parts`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(30))
        h.dispatch(ReadingpinacothecaEvent.SetLights(2))
        // 30/120×0.5 + 2/8×0.5 = 0.125 + 0.125 = 0.25。
        assertEquals(0.25f, h.state.circulation, 1e-4f)
    }

    @Test
    fun `frames below four clamps to four and counts clamped`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(-3))
        assertEquals(4, h.state.spec.frameCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpinacothecaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpinacothecaStage.Degraded, h.stage)
    }

    @Test
    fun `frames above one twenty clamps to one twenty`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(200))
        assertEquals(120, h.state.spec.frameCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lights below one clamps to one`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(0))
        assertEquals(1, h.state.spec.trackLightRows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lights above eight clamps to eight`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(12))
        assertEquals(8, h.state.spec.trackLightRows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lights over six are flagged glaring`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(7))
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
        assertEquals(ReadingpinacothecaMark.GLARING, h.lastMark)
        assertEquals(ReadingpinacothecaStage.Degraded, h.stage)
    }

    @Test
    fun `lights exactly six do not glare`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(6))
        assertFalse(h.state.glaring)
        assertEquals(0, h.stats.glaringCount)
    }

    @Test
    fun `repeating same frames and lights is idempotent`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpinacothecaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.circulation, 1e-4f)
    }

    @Test
    fun `lights before frames is rejected and stays empty`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        assertEquals(ReadingpinacothecaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpinacothecaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        h.dispatch(ReadingpinacothecaEvent.Reset)
        assertEquals(ReadingpinacothecaStage.Empty, h.stage)
        assertEquals(0f, h.state.circulation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(200))
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        assertEquals(ReadingpinacothecaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(200))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpinacothecaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设画框 + 设顶灯两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(4))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅画框 120、顶灯未设取 1，动线 = 120/120×0.5 + 1/8×0.5 = 0.5625；顶灯未超 6 排不眩光。
    @Test
    fun `frames only blends minimum light part`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(120))
        assertEquals(0.5625f, h.state.circulation, 1e-4f)
        assertFalse(h.state.glaring)
    }

    // 眩光状态延续到画框事件时，画框事件只回读标记，不二次累计眩光计数。
    @Test
    fun `remaining glaring on frames event does not increment count again`() {
        val h = ReadingpinacothecaHost()
        h.dispatch(ReadingpinacothecaEvent.SetFrames(60))
        h.dispatch(ReadingpinacothecaEvent.SetLights(7))
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
        h.dispatch(ReadingpinacothecaEvent.SetFrames(50))
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
    }
}
