package io.legado.app.core.host.daphneform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瑞香纹花簇配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DaphneformHostTest {

    private fun host() = DaphneformHost()

    private fun inspect(h: DaphneformHost, count: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(clusterCount = count, clusterDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `six clusters resolve ready with step sixty`() {
        val h = host()
        inspect(h, 6, 30)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.clusterCount)
        assertEquals(30, h.state.clusterDiameter)
        assertEquals(60, h.state.perFlowerStep)
        assertEquals(0, h.state.layerCount)
        assertFalse(h.state.tooDense)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("daphneform-ready", h.state.messageKey)
        assertEquals("daphneform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `default base span stays three sixty`() {
        val h = host()
        inspect(h, 6, 30)
        assertEquals(360, h.state.baseSpan)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `step equal to diameter is not dense`() {
        val h = host()
        inspect(h, 9, 40)
        assertEquals(40, h.state.perFlowerStep)
        assertEquals(1, h.state.layerCount)
        assertFalse(h.state.tooDense)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `step below diameter flags dense and backs off count`() {
        val h = host()
        inspect(h, 12, 40)
        assertEquals(30, h.state.perFlowerStep)
        assertEquals(1, h.state.layerCount)
        assertTrue(h.state.tooDense)
        assertEquals(FormReason.TOO_DENSE, h.state.reason)
        assertEquals("daphneform-too-dense", h.state.messageKey)
        assertEquals("daphneform-advice-reduce-count", h.state.adviceKey)
        assertEquals(FormMark.TOO_DENSE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(9, h.state.advisedCount)
    }

    @Test
    fun `seven clusters step truncates to fifty one`() {
        val h = host()
        inspect(h, 7, 30)
        assertEquals(51, h.state.perFlowerStep)
        assertEquals(0, h.state.layerCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `single cluster step stays base span and layer zero`() {
        val h = host()
        inspect(h, 1, 50)
        assertEquals(360, h.state.perFlowerStep)
        assertEquals(0, h.state.layerCount)
        assertFalse(h.state.tooDense)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 40)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.COUNT_ZERO, h.state.reason)
        assertEquals("daphneform-count-zero", h.state.messageKey)
        assertEquals("daphneform-advice-set-count", h.state.adviceKey)
        assertEquals(FormMark.COUNT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `diameter zero reports empty key and keeps step`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(FormReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("daphneform-diameter-zero", h.state.messageKey)
        assertEquals("daphneform-advice-set-diameter", h.state.adviceKey)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(60, h.state.perFlowerStep)
        assertEquals(0, h.state.layerCount)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 40)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("daphneform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 6, -2)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count zero takes precedence over diameter zero`() {
        val h = host()
        inspect(h, 0, 0)
        assertEquals(FormReason.COUNT_ZERO, h.state.reason)
        assertEquals(FormMark.COUNT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 30)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 6, 30)
        inspect(h, 9, 40)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `dense count accumulates`() {
        val h = host()
        inspect(h, 12, 40)
        inspect(h, 20, 50)
        assertEquals(2, h.stats.denseCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["denseCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 6, 30)
        h.dispatch(FormEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(FormMark.READY, h.lastMark)
    }

    // 对账 · 簇径过大反推建议簇数不足一时钳到 1，仍记过密降级。
    @Test
    fun `back off count clamped to one`() {
        val h = host()
        inspect(h, 12, 400)
        assertTrue(h.state.tooDense)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }
}
