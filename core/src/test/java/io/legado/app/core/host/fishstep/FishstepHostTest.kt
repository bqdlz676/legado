package io.legado.app.core.host.fishstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鱼纹压印·尾摆幅度纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FishstepHostTest {

    private fun host() = FishstepHost()

    private fun sway(h: FishstepHost, body: Int, angle: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Sway(bodyLength = body, tailAngle = angle, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `small angle stays in frame`() {
        val h = host()
        sway(h, 40, 20)
        assertTrue(h.state.resolved)
        assertFalse(h.state.outOfFrame)
        assertEquals(10, h.state.fishWidth)
        assertEquals(5, h.state.halfFrame)
        assertEquals(4, h.state.tailOffset)
        assertEquals(22, h.state.advisedAngle)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("fishstep-ready", h.state.messageKey)
        assertEquals("fishstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `large angle goes out of frame`() {
        val h = host()
        sway(h, 40, 90)
        assertFalse(h.state.resolved)
        assertTrue(h.state.outOfFrame)
        assertEquals(10, h.state.fishWidth)
        assertEquals(5, h.state.halfFrame)
        assertEquals(20, h.state.tailOffset)
        assertEquals(22, h.state.advisedAngle)
        assertEquals(StepReason.OUT_OF_FRAME, h.state.reason)
        assertEquals("fishstep-out-of-frame", h.state.messageKey)
        assertEquals("fishstep-advice-lower-angle", h.state.adviceKey)
        assertEquals(StepMark.OUT_OF_FRAME, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero angle reports empty key`() {
        val h = host()
        sway(h, 40, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.NO_SWING, h.state.reason)
        assertEquals("fishstep-no-swing", h.state.messageKey)
        assertEquals("fishstep-advice-set-angle", h.state.adviceKey)
        assertEquals(10, h.state.fishWidth)
        assertEquals(5, h.state.halfFrame)
        assertEquals(0, h.state.tailOffset)
        assertEquals(22, h.state.advisedAngle)
        assertEquals(StepMark.NO_SWING, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `offset equal to half frame does not go out`() {
        val h = host()
        sway(h, 180, 22)
        assertEquals(45, h.state.fishWidth)
        assertEquals(22, h.state.halfFrame)
        assertEquals(22, h.state.tailOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `offset just over half frame goes out`() {
        val h = host()
        sway(h, 180, 23)
        assertEquals(45, h.state.fishWidth)
        assertEquals(22, h.state.halfFrame)
        assertEquals(23, h.state.tailOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `tiny body yields zero offset and stays ready`() {
        val h = host()
        sway(h, 8, 10)
        assertEquals(2, h.state.fishWidth)
        assertEquals(1, h.state.halfFrame)
        assertEquals(0, h.state.tailOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `zero body length fails`() {
        val h = host()
        sway(h, 0, 30)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("fishstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative body length fails`() {
        val h = host()
        sway(h, -1, 30)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative angle fails`() {
        val h = host()
        sway(h, 40, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `angle over full turn fails`() {
        val h = host()
        sway(h, 40, 361)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `full turn angle is valid and goes out`() {
        val h = host()
        sway(h, 40, 360)
        assertEquals(80, h.state.tailOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        sway(h, 40, 20)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        sway(h, 40, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["outCount"])
    }

    @Test
    fun `out counters accumulate across sways`() {
        val h = host()
        sway(h, 40, 90)
        sway(h, 180, 23)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.outCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed sway keeps previous valid resolution`() {
        val h = host()
        sway(h, 40, 20)
        sway(h, -2, 1)
        assertTrue(h.state.resolved)
        assertEquals(40, h.state.bodyLength)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        sway(h, 40, 20)
        sway(h, 40, 90)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `综合批次六计数与快照键集合`() {
        val h = host()
        sway(h, 40, 20)
        sway(h, 40, 0)
        sway(h, 40, 90)
        sway(h, 0, 30)
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.outCount)
        assertEquals(1, s.invalidCount)
        val snap = s.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("outCount"))
        assertTrue(snap.containsKey("degradedCount"))
    }

    @Test
    fun `复位保留累计统计失败事件不冲抵前态计数`() {
        val h = host()
        sway(h, 40, 20)
        h.dispatch(StepEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.emptyCount)

        val h2 = host()
        sway(h2, 40, 20)
        sway(h2, -2, 1)
        assertEquals(1, h2.stats.readyCount)
        assertEquals(1, h2.stats.invalidCount)
        assertEquals(2, h2.stats.eventTotal)
    }
}
