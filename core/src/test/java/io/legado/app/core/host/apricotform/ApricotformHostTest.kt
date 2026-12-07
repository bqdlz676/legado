package io.legado.app.core.host.apricotform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 杏花纹花形配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ApricotformHostTest {

    private fun host() = ApricotformHost()

    private fun inspect(h: ApricotformHost, petals: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(petalCount = petals, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal petals resolve ready`() {
        val h = host()
        inspect(h, 6, 120)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(120, h.state.flowerDiameter)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(20, h.state.petalWidth)
        assertFalse(h.state.needReduce)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("apricotform-ready", h.state.messageKey)
        assertEquals("apricotform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `angle exactly thirty six is not reduced`() {
        val h = host()
        inspect(h, 10, 100)
        assertEquals(36, h.state.perPetalAngle)
        assertEquals(10, h.state.petalWidth)
        assertFalse(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `angle just under thirty six reduces petals`() {
        val h = host()
        inspect(h, 11, 110)
        assertEquals(32, h.state.perPetalAngle)
        assertEquals(10, h.state.petalWidth)
        assertTrue(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(FormReason.TOO_NARROW, h.state.reason)
        assertEquals("apricotform-too-narrow", h.state.messageKey)
        assertEquals("apricotform-advice-reduce-petals", h.state.adviceKey)
        assertEquals(FormMark.TOO_NARROW, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `thirteen petals are narrow`() {
        val h = host()
        inspect(h, 13, 130)
        assertEquals(27, h.state.perPetalAngle)
        assertEquals(10, h.state.petalWidth)
        assertTrue(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `petal zero reports empty key`() {
        val h = host()
        inspect(h, 0, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.PETAL_ZERO, h.state.reason)
        assertEquals("apricotform-petal-zero", h.state.messageKey)
        assertEquals("apricotform-advice-set-petals", h.state.adviceKey)
        assertEquals(0, h.state.petalCount)
        assertEquals(80, h.state.flowerDiameter)
        assertEquals(0, h.state.perPetalAngle)
        assertEquals(0, h.state.petalWidth)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormMark.PETAL_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 6, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("apricotform-diameter-zero", h.state.messageKey)
        assertEquals("apricotform-advice-set-diameter", h.state.adviceKey)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(0, h.state.petalWidth)
        assertEquals(6, h.state.advisedCount)
        assertEquals(FormMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative petals fails`() {
        val h = host()
        inspect(h, -1, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("apricotform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 6, -5)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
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
        inspect(h, 5, 90)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10)
        inspect(h, 10, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `large dimensions do not overflow`() {
        val h = host()
        inspect(h, 5, 100000)
        assertEquals(72, h.state.perPetalAngle)
        assertEquals(20000, h.state.petalWidth)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diameterZeroCount"])
        assertEquals(0, snap["narrowCount"])
    }
}
