package io.legado.app.core.host.lilacform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丁香纹层位配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LilacformHostTest {

    private fun host() = LilacformHost()

    private fun inspect(h: LilacformHost, flowerCount: Int, racemeLength: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(flowerCount = flowerCount, racemeLength = racemeLength, nowMs = nowMs))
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
    fun `six flowers length sixty ready with height ten and gap twelve`() {
        val h = host()
        inspect(h, 6, 60)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.flowerCount)
        assertEquals(60, h.state.racemeLength)
        assertEquals(10, h.state.layerHeight)
        assertEquals(12, h.state.innerGap)
        assertFalse(h.state.crowded)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("lilacform-ready", h.state.messageKey)
        assertEquals("lilacform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `ten flowers length sixty sits at diameter boundary and stays ready`() {
        val h = host()
        inspect(h, 10, 60)
        assertEquals(6, h.state.layerHeight)
        assertEquals(6, h.state.innerGap)
        assertFalse(h.state.crowded)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `eleven flowers length sixty crowds and degrades`() {
        val h = host()
        inspect(h, 11, 60)
        assertEquals(5, h.state.layerHeight)
        assertEquals(6, h.state.innerGap)
        assertTrue(h.state.crowded)
        assertEquals(FormReason.CROWDED, h.state.reason)
        assertEquals("lilacform-crowded", h.state.messageKey)
        assertEquals("lilacform-advice-extend-length", h.state.adviceKey)
        assertEquals(FormMark.CROWDED, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(66, h.state.advisedLength)
    }

    @Test
    fun `five flowers length sixty two truncates gap`() {
        val h = host()
        inspect(h, 5, 62)
        assertEquals(12, h.state.layerHeight)
        assertEquals(15, h.state.innerGap)
        assertFalse(h.state.crowded)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `single flower keeps full length as gap`() {
        val h = host()
        inspect(h, 1, 12)
        assertEquals(12, h.state.layerHeight)
        assertEquals(12, h.state.innerGap)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `flower zero reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.FLOWER_ZERO, h.state.reason)
        assertEquals("lilacform-flower-zero", h.state.messageKey)
        assertEquals("lilacform-advice-set-count", h.state.adviceKey)
        assertEquals(FormMark.FLOWER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.state.advisedLength)
    }

    @Test
    fun `length zero reports empty key and keeps advised length`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(FormReason.LENGTH_ZERO, h.state.reason)
        assertEquals("lilacform-length-zero", h.state.messageKey)
        assertEquals("lilacform-advice-set-length", h.state.adviceKey)
        assertEquals(FormMark.LENGTH_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(36, h.state.advisedLength)
    }

    @Test
    fun `negative flower count fails`() {
        val h = host()
        inspect(h, -1, 60)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("lilacform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 6, -2)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `flower zero takes precedence over length zero`() {
        val h = host()
        inspect(h, 0, 0)
        assertEquals(FormReason.FLOWER_ZERO, h.state.reason)
        assertEquals(FormMark.FLOWER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `seven flowers length forty crowds`() {
        val h = host()
        inspect(h, 7, 40)
        assertEquals(5, h.state.layerHeight)
        assertEquals(6, h.state.innerGap)
        assertTrue(h.state.crowded)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(42, h.state.advisedLength)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 60)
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
        inspect(h, 6, 60)
        inspect(h, 5, 62)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `crowd count accumulates`() {
        val h = host()
        inspect(h, 11, 60)
        inspect(h, 7, 40)
        assertEquals(2, h.stats.crowdCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdCount"])
        assertEquals(0, snap["flowerZeroCount"])
        assertEquals(0, snap["lengthZeroCount"])
    }

    @Test
    fun `ready state keeps input echo`() {
        val h = host()
        inspect(h, 9, 72)
        assertTrue(h.state.resolved)
        assertEquals(9, h.state.flowerCount)
        assertEquals(72, h.state.racemeLength)
        assertEquals(8, h.state.layerHeight)
        assertEquals(FormStage.Ready, h.stage)
    }
}
