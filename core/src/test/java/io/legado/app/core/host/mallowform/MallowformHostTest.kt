package io.legado.app.core.host.mallowform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 葵纹瓣形纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MallowformHostTest {

    private fun host() = MallowformHost()

    private fun inspect(h: MallowformHost, petals: Int, diameter: Int, nowMs: Long = 0L) {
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
    fun `six petals resolve ready`() {
        val h = host()
        inspect(h, 6, 24)
        assertTrue(h.state.resolved)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(12, h.state.petalLength)
        assertFalse(h.state.needReduce)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("mallowform-ready", h.state.messageKey)
        assertEquals("mallowform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `many petals degrade and need reduce`() {
        val h = host()
        inspect(h, 24, 24)
        assertFalse(h.state.resolved)
        assertEquals(15, h.state.perPetalAngle)
        assertEquals(12, h.state.petalLength)
        assertTrue(h.state.needReduce)
        assertEquals(FormReason.TOO_MANY, h.state.reason)
        assertEquals("mallowform-too-many", h.state.messageKey)
        assertEquals("mallowform-advice-reduce-petals", h.state.adviceKey)
        assertEquals(FormMark.TOO_MANY, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `angle exactly twenty is not reduce`() {
        val h = host()
        inspect(h, 18, 24)
        assertEquals(20, h.state.perPetalAngle)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `angle just under twenty reduces`() {
        val h = host()
        inspect(h, 19, 24)
        assertEquals(18, h.state.perPetalAngle)
        assertTrue(h.state.needReduce)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `zero diameter reports empty key`() {
        val h = host()
        inspect(h, 6, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.NO_SIZE, h.state.reason)
        assertEquals("mallowform-no-size", h.state.messageKey)
        assertEquals("mallowform-advice-set-diameter", h.state.adviceKey)
        assertEquals(60, h.state.perPetalAngle)
        assertEquals(0, h.state.petalLength)
        assertEquals(FormMark.NO_SIZE, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `zero petal count fails invalid`() {
        val h = host()
        inspect(h, 0, 24)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("mallowform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative petal count fails`() {
        val h = host()
        inspect(h, -1, 24)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 6, -1)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 6, 24)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only ready count`() {
        val h = host()
        inspect(h, 6, 24)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
    }

    @Test
    fun `degrade and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 24, 24)
        inspect(h, 6, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 6, 24)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `petal length truncates integer division`() {
        val h = host()
        inspect(h, 6, 11)
        assertEquals(5, h.state.petalLength)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `petal angle truncates integer division`() {
        val h = host()
        inspect(h, 7, 30)
        assertEquals(51, h.state.perPetalAngle)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 6, 24)
        inspect(h, 24, 24)
        h.dispatch(FormEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
