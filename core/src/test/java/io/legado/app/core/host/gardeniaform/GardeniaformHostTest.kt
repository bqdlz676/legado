package io.legado.app.core.host.gardeniaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栀子纹瓣位配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GardeniaformHostTest {

    private fun host() = GardeniaformHost()

    private fun inspect(h: GardeniaformHost, count: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(petalCount = count, flowerDiameter = diameter, nowMs = nowMs))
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
    fun `six petals resolve ready with angle sixty`() {
        val h = host()
        inspect(h, 6, 120)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(120, h.state.flowerDiameter)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(60, h.state.petalLength)
        assertFalse(h.state.needReduce)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("gardeniaform-ready", h.state.messageKey)
        assertEquals("gardeniaform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `default count stays six in ready resolution`() {
        val h = host()
        inspect(h, 6, 120)
        assertEquals(6, h.state.defaultCount)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `angle exactly thirty is not reduce`() {
        val h = host()
        inspect(h, 12, 120)
        assertEquals(30, h.state.perPetalAngle)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `angle below thirty reduces petals and falls back to six`() {
        val h = host()
        inspect(h, 13, 120)
        assertEquals(27, h.state.perPetalAngle)
        assertTrue(h.state.needReduce)
        assertEquals(FormReason.TOO_MANY, h.state.reason)
        assertEquals("gardeniaform-too-many", h.state.messageKey)
        assertEquals("gardeniaform-advice-reduce-count", h.state.adviceKey)
        assertEquals(FormMark.TOO_MANY, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `nine petals angle forty ready`() {
        val h = host()
        inspect(h, 9, 120)
        assertEquals(40, h.state.perPetalAngle)
        assertEquals(60, h.state.petalLength)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `count zero reports empty key`() {
        val h = host()
        inspect(h, 0, 120)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.COUNT_ZERO, h.state.reason)
        assertEquals("gardeniaform-count-zero", h.state.messageKey)
        assertEquals("gardeniaform-advice-set-count", h.state.adviceKey)
        assertEquals(FormMark.COUNT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `diameter zero reports empty key and keeps angle`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(FormReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("gardeniaform-diameter-zero", h.state.messageKey)
        assertEquals("gardeniaform-advice-set-diameter", h.state.adviceKey)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(0, h.state.petalLength)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 120)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("gardeniaform-invalid-input", h.lastHint)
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
    fun `odd diameter truncates petal length`() {
        val h = host()
        inspect(h, 6, 121)
        assertEquals(60, h.state.petalLength)
        assertEquals(FormStage.Ready, h.stage)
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
        inspect(h, 6, 120)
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
        inspect(h, 6, 120)
        inspect(h, 9, 120)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reduce count accumulates`() {
        val h = host()
        inspect(h, 13, 120)
        inspect(h, 20, 120)
        assertEquals(2, h.stats.reduceCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
    }

    @Test
    fun `综合批次就绪减瓣零值非法各分项计数回查`() {
        val h = host()
        inspect(h, 6, 120)
        inspect(h, 12, 120)
        inspect(h, 13, 120)
        inspect(h, 0, 120)
        inspect(h, 6, 0)
        inspect(h, -1, 120)
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(2, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(2, s.emptyCount)
        assertEquals(1, s.countZeroCount)
        assertEquals(1, s.diameterZeroCount)
        assertEquals(1, s.reduceCount)
        assertEquals(1, s.invalidCount)
    }

    @Test
    fun `空态后再入合法恢复就绪复位保留统计`() {
        val h = host()
        inspect(h, 0, 120)
        inspect(h, 6, 120)
        assertEquals(FormStage.Ready, h.stage)
        assertTrue(h.state.resolved)

        h.dispatch(FormEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(FormStage.Empty, h.stage)
    }
}
