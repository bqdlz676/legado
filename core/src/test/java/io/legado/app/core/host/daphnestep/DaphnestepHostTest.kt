package io.legado.app.core.host.daphnestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瑞香纹花序间距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DaphnestepHostTest {

    private fun host() = DaphnestepHost()

    private fun inspect(h: DaphnestepHost, spikes: Int, width: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(spikeCount = spikes, sheetWidth = width, flowerDiameter = diameter, nowMs = nowMs))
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
    fun `four spikes resolve ready with gap eighty`() {
        val h = host()
        inspect(h, 4, 360, 40)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.spikeCount)
        assertEquals(360, h.state.sheetWidth)
        assertEquals(40, h.state.flowerDiameter)
        assertEquals(80, h.state.perGap)
        assertEquals(0, h.state.tailRemain)
        assertFalse(h.state.needReduce)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("daphnestep-ready", h.state.messageKey)
        assertEquals("daphnestep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(4, h.state.advisedSpikes)
    }

    @Test
    fun `remainder one lands in tail width`() {
        val h = host()
        inspect(h, 4, 201, 20)
        assertEquals(45, h.state.perGap)
        assertEquals(1, h.state.tailRemain)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `gap below diameter flags reduce and backs off spikes`() {
        val h = host()
        inspect(h, 10, 360, 40)
        assertEquals(32, h.state.perGap)
        assertEquals(0, h.state.tailRemain)
        assertTrue(h.state.needReduce)
        assertEquals(StepReason.TOO_MANY, h.state.reason)
        assertEquals("daphnestep-too-many", h.state.messageKey)
        assertEquals("daphnestep-advice-reduce-spikes", h.state.adviceKey)
        assertEquals(StepMark.TOO_MANY, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(4, h.state.advisedSpikes)
    }

    @Test
    fun `gap equal to diameter does not reduce`() {
        val h = host()
        inspect(h, 8, 360, 40)
        assertEquals(40, h.state.perGap)
        assertFalse(h.state.needReduce)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 360, 40)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals("daphnestep-count-zero", h.state.messageKey)
        assertEquals("daphnestep-advice-set-count", h.state.adviceKey)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(4, h.state.advisedSpikes)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 4, 0, 40)
        assertEquals(StepReason.WIDTH_ZERO, h.state.reason)
        assertEquals("daphnestep-width-zero", h.state.messageKey)
        assertEquals("daphnestep-advice-set-width", h.state.adviceKey)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.state.perGap)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 4, 360, 0)
        assertEquals(StepReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("daphnestep-diameter-zero", h.state.messageKey)
        assertEquals("daphnestep-advice-set-diameter", h.state.adviceKey)
        assertEquals(StepMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 360, 40)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("daphnestep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 4, -3, 40)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 4, 360, -2)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count zero takes precedence over width and diameter zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(StepReason.COUNT_ZERO, h.state.reason)
        assertEquals(StepMark.COUNT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 360, 40)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 4, 360, 40)
        inspect(h, 8, 360, 40)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reduce count accumulates`() {
        val h = host()
        inspect(h, 10, 360, 40)
        inspect(h, 12, 300, 30)
        assertEquals(2, h.stats.reduceCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 360, 40)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["widthZeroCount"])
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 4, 360, 40)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(StepMark.READY, h.lastMark)
    }

    // 对账 · 本宽偏窄反推建议花序不足一时钳到 1，余宽落末序。
    @Test
    fun `back off spikes clamped to one`() {
        val h = host()
        inspect(h, 10, 60, 40)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.advisedSpikes)
        assertEquals(0, h.state.tailRemain)
        assertEquals(StepStage.Degraded, h.stage)
    }
}
