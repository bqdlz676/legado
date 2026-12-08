package io.legado.app.core.host.magnolform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玉兰纹花瓣配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MagnolformHostTest {

    private fun host() = MagnolformHost()

    private fun inspect(h: MagnolformHost, petals: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(petalCount = petals, flowerDiameter = diameter, nowMs = nowMs))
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
        inspect(h, 6, 30)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(30, h.state.flowerDiameter)
        assertEquals(60, h.state.anglePerPetal)
        assertEquals(5, h.state.petalThickness)
        assertFalse(h.state.needReduce)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("magnolform-ready", h.state.messageKey)
        assertEquals("magnolform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `base span stays three sixty and advised equals count`() {
        val h = host()
        inspect(h, 6, 30)
        assertEquals(360, h.state.baseSpan)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `eight petals angle forty five boundary does not reduce`() {
        val h = host()
        inspect(h, 8, 32)
        assertEquals(45, h.state.anglePerPetal)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(8, h.state.advisedCount)
    }

    @Test
    fun `nine petals angle forty flags reduce and backs off to eight`() {
        val h = host()
        inspect(h, 9, 40)
        assertEquals(40, h.state.anglePerPetal)
        assertEquals(4, h.state.petalThickness)
        assertTrue(h.state.needReduce)
        assertEquals(FormReason.NEED_REDUCE, h.state.reason)
        assertEquals("magnolform-need-reduce", h.state.messageKey)
        assertEquals("magnolform-advice-reduce-petal", h.state.adviceKey)
        assertEquals(FormMark.NEED_REDUCE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(8, h.state.advisedCount)
    }

    @Test
    fun `ten petals angle thirty six reduces`() {
        val h = host()
        inspect(h, 10, 20)
        assertEquals(36, h.state.anglePerPetal)
        assertTrue(h.state.needReduce)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `seven petals angle truncates to fifty one`() {
        val h = host()
        inspect(h, 7, 28)
        assertEquals(51, h.state.anglePerPetal)
        assertEquals(4, h.state.petalThickness)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `single petal angle three sixty and thickness equals diameter`() {
        val h = host()
        inspect(h, 1, 50)
        assertEquals(360, h.state.anglePerPetal)
        assertEquals(50, h.state.petalThickness)
        assertFalse(h.state.needReduce)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `thickness truncates integer division`() {
        val h = host()
        inspect(h, 10, 17)
        assertEquals(36, h.state.anglePerPetal)
        assertEquals(1, h.state.petalThickness)
        assertTrue(h.state.needReduce)
    }

    @Test
    fun `petal zero reports empty key`() {
        val h = host()
        inspect(h, 0, 40)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.PETAL_ZERO, h.state.reason)
        assertEquals("magnolform-petal-zero", h.state.messageKey)
        assertEquals("magnolform-advice-set-petal", h.state.adviceKey)
        assertEquals(FormMark.PETAL_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(6, h.state.advisedCount)
    }

    @Test
    fun `diameter zero reports empty key and keeps angle`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(FormReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("magnolform-diameter-zero", h.state.messageKey)
        assertEquals("magnolform-advice-set-diameter", h.state.adviceKey)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(60, h.state.anglePerPetal)
        assertEquals(0, h.state.petalThickness)
    }

    @Test
    fun `petal zero takes precedence over diameter zero`() {
        val h = host()
        inspect(h, 0, 0)
        assertEquals(FormReason.PETAL_ZERO, h.state.reason)
        assertEquals(FormMark.PETAL_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative petal count fails`() {
        val h = host()
        inspect(h, -1, 40)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("magnolform-invalid-input", h.lastHint)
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
        inspect(h, 8, 32)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reduce count accumulates`() {
        val h = host()
        inspect(h, 9, 40)
        inspect(h, 10, 20)
        assertEquals(2, h.stats.reduceCount)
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
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
    }
}
