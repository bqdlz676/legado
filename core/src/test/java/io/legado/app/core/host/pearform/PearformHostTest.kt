package io.legado.app.core.host.pearform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梨花纹压印瓣形配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PearformHostTest {

    private fun host() = PearformHost()

    private fun inspect(h: PearformHost, count: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(petalCount = count, flowerDiameter = diameter, nowMs = nowMs))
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
    fun `normal eight petals resolve ready`() {
        val h = host()
        inspect(h, 8, 100)
        assertTrue(h.state.resolved)
        assertEquals(8, h.state.petalCount)
        assertEquals(100, h.state.flowerDiameter)
        assertEquals(45, h.state.anglePerPetal)
        assertEquals(50, h.state.petalLength)
        assertFalse(h.state.needTrim)
        assertEquals(8, h.state.suggestedCount)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("pearform-ready", h.state.messageKey)
        assertEquals("pearform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `ten petals angle exactly thirty six is not trim`() {
        val h = host()
        inspect(h, 10, 60)
        assertEquals(36, h.state.anglePerPetal)
        assertEquals(30, h.state.petalLength)
        assertFalse(h.state.needTrim)
        assertEquals(10, h.state.suggestedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `eleven petals angle under thirty six trims`() {
        val h = host()
        inspect(h, 11, 44)
        assertEquals(32, h.state.anglePerPetal)
        assertEquals(22, h.state.petalLength)
        assertTrue(h.state.needTrim)
        assertEquals(10, h.state.suggestedCount)
        assertEquals(FormReason.TRIM, h.state.reason)
        assertEquals("pearform-trim", h.state.messageKey)
        assertEquals("pearform-advice-reduce-petals", h.state.adviceKey)
        assertEquals(FormMark.TRIM, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `twelve petals also trims`() {
        val h = host()
        inspect(h, 12, 60)
        assertEquals(30, h.state.anglePerPetal)
        assertTrue(h.state.needTrim)
        assertEquals(10, h.state.suggestedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `petal zero reports empty key`() {
        val h = host()
        inspect(h, 0, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.PETAL_ZERO, h.state.reason)
        assertEquals("pearform-petal-zero", h.state.messageKey)
        assertEquals("pearform-advice-set-petals", h.state.adviceKey)
        assertEquals(0, h.state.anglePerPetal)
        assertEquals(0, h.state.suggestedCount)
        assertEquals(FormMark.PETAL_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `diameter zero reports empty key`() {
        val h = host()
        inspect(h, 8, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.DIAM_ZERO, h.state.reason)
        assertEquals("pearform-diameter-zero", h.state.messageKey)
        assertEquals("pearform-advice-check-diameter", h.state.adviceKey)
        assertEquals(45, h.state.anglePerPetal)
        assertEquals(0, h.state.petalLength)
        assertEquals(FormMark.DIAM_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative petal count fails`() {
        val h = host()
        inspect(h, -1, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("pearform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 8, -5)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 8, 100)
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
        inspect(h, 8, 100)
        inspect(h, 5, 50)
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
    fun `angle truncates to integer quotient`() {
        val h = host()
        inspect(h, 7, 70)
        assertEquals(51, h.state.anglePerPetal)
        assertEquals(35, h.state.petalLength)
        assertFalse(h.state.needTrim)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `large diameter does not overflow`() {
        val h = host()
        inspect(h, 100, 200000)
        assertEquals(3, h.state.anglePerPetal)
        assertEquals(100000, h.state.petalLength)
        assertTrue(h.state.needTrim)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `trim branch records trim count`() {
        val h = host()
        inspect(h, 12, 60)
        assertEquals(1, h.stats.trimCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 8, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["trimCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diamZeroCount"])
    }
}
