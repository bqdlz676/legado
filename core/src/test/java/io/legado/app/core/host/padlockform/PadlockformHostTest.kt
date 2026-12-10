package io.legado.app.core.host.padlockform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁具体形配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PadlockformHostTest {

    private fun host() = PadlockformHost()

    private fun inspect(h: PadlockformHost, length: Int, width: Int, spring: Int, tooth: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(bodyLength = length, bodyWidth = width, springCount = spring, toothCount = tooth, nowMs = nowMs))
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
    fun `normal lock resolves ready with estimates`() {
        val h = host()
        inspect(h, 80, 30, 4, 5)
        assertTrue(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(625, h.state.comboCount)
        assertFalse(h.state.comboCapped)
        assertEquals(0.0016, h.state.collisionRate, 1e-9)
        assertEquals(24, h.state.insertionDepth)
        assertEquals(40, h.state.breakTorque)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `combo count exact for two springs three teeth`() {
        val h = host()
        inspect(h, 60, 20, 2, 3)
        assertEquals(9, h.state.comboCount)
        assertEquals(1.0 / 9, h.state.collisionRate, 1e-9)
        assertEquals(13, h.state.insertionDepth)
        assertEquals(12, h.state.breakTorque)
    }

    @Test
    fun `combo capped at one million for huge exponent`() {
        val h = host()
        inspect(h, 60, 20, 7, 10)
        assertEquals(1_000_000, h.state.comboCount)
        assertTrue(h.state.comboCapped)
        assertEquals(1e-6, h.state.collisionRate, 1e-12)
        assertEquals(1, h.stats.cappedCount)
    }

    @Test
    fun `single spring single tooth boundary`() {
        val h = host()
        inspect(h, 50, 20, 1, 1)
        assertEquals(1, h.state.comboCount)
        assertEquals(1.0, h.state.collisionRate, 1e-9)
        assertEquals(10, h.state.insertionDepth)
        assertEquals(2, h.state.breakTorque)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `spring zero reports empty`() {
        val h = host()
        inspect(h, 60, 20, 0, 5)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.SPRING_ZERO, h.state.reason)
        assertEquals("padlockform-spring-zero", h.state.messageKey)
        assertEquals(0, h.state.comboCount)
        assertEquals(0, h.state.insertionDepth)
        assertEquals(0, h.state.breakTorque)
        assertEquals(FormMark.SPRING_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.springZeroCount)
    }

    @Test
    fun `tooth zero reports empty`() {
        val h = host()
        inspect(h, 60, 20, 4, 0)
        assertEquals(FormReason.TOOTH_ZERO, h.state.reason)
        assertEquals("padlockform-tooth-zero", h.state.messageKey)
        assertEquals(0, h.state.comboCount)
        assertEquals(FormMark.TOOTH_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.toothZeroCount)
    }

    @Test
    fun `body length zero reports empty`() {
        val h = host()
        inspect(h, 0, 20, 4, 5)
        assertEquals(FormReason.BODY_ZERO, h.state.reason)
        assertEquals("padlockform-body-zero", h.state.messageKey)
        assertEquals(FormMark.BODY_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.bodyZeroCount)
    }

    @Test
    fun `body width zero reports empty`() {
        val h = host()
        inspect(h, 60, 0, 4, 5)
        assertEquals(FormReason.BODY_ZERO, h.state.reason)
        assertEquals(FormMark.BODY_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative spring fails`() {
        val h = host()
        inspect(h, 60, 20, -1, 5)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("padlockform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative tooth fails`() {
        val h = host()
        inspect(h, 60, 20, 4, -3)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 60, -5, 4, 5)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `repeat same input stays idempotent`() {
        val h = host()
        inspect(h, 80, 30, 4, 5)
        val first = h.state
        inspect(h, 80, 30, 4, 5)
        assertEquals(first.reason, h.state.reason)
        assertEquals(first.comboCount, h.state.comboCount)
        assertEquals(first.insertionDepth, h.state.insertionDepth)
        assertEquals(first.breakTorque, h.state.breakTorque)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 80, 30, 4, 5)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 80, 30, 4, 5)
        inspect(h, -1, 20, 4, 5)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(0, snap["springZeroCount"])
        assertEquals(0, snap["toothZeroCount"])
        assertEquals(0, snap["bodyZeroCount"])
        assertEquals(0, snap["cappedCount"])
    }

    @Test
    fun `advice keys follow attribution and ready hint clears`() {
        val ready = host()
        inspect(ready, 80, 30, 4, 5)
        assertEquals("padlockform-advice-none", ready.state.adviceKey)
        assertEquals("", ready.lastHint)

        val springZero = host()
        inspect(springZero, 60, 20, 0, 5)
        assertEquals("padlockform-advice-set-spring", springZero.state.adviceKey)

        val bodyZero = host()
        inspect(bodyZero, 0, 20, 4, 5)
        assertEquals("padlockform-advice-set-body", bodyZero.state.adviceKey)
    }

    @Test
    fun `negative length fails and empty count accumulates`() {
        val h = host()
        inspect(h, -1, 20, 4, 5)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)

        val zeros = host()
        inspect(zeros, 60, 20, 0, 5)
        inspect(zeros, 0, 20, 4, 5)
        assertEquals(2, zeros.stats.emptyCount)
    }
}
