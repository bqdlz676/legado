package io.legado.app.core.host.chrysopetal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菊瓣瓣位配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChrysopetalHostTest {

    private fun host() = ChrysopetalHost()

    private fun inspect(h: ChrysopetalHost, count: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(PetalEvent.Inspect(petalCount = count, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(PetalReason.READY, h.state.reason)
        assertEquals(PetalStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal ratio resolves ready`() {
        val h = host()
        inspect(h, 12, 60)
        assertTrue(h.state.resolved)
        assertEquals(30, h.state.perPetalAngle)
        assertEquals(5, h.state.petalWidth)
        assertFalse(h.state.needReduce)
        assertEquals(PetalReason.READY, h.state.reason)
        assertEquals("chrysopetal-ready", h.state.messageKey)
        assertEquals("chrysopetal-advice-none", h.state.adviceKey)
        assertEquals(PetalMark.READY, h.lastMark)
        assertEquals(PetalStage.Ready, h.stage)
    }

    @Test
    fun `angle exactly fifteen is not reduce`() {
        val h = host()
        inspect(h, 24, 72)
        assertEquals(15, h.state.perPetalAngle)
        assertEquals(3, h.state.petalWidth)
        assertFalse(h.state.needReduce)
        assertEquals(PetalStage.Ready, h.stage)
    }

    @Test
    fun `angle just under fifteen reduces`() {
        val h = host()
        inspect(h, 25, 75)
        assertEquals(14, h.state.perPetalAngle)
        assertEquals(3, h.state.petalWidth)
        assertTrue(h.state.needReduce)
        assertEquals(PetalReason.TOO_MANY, h.state.reason)
        assertEquals("chrysopetal-too-many", h.state.messageKey)
        assertEquals("chrysopetal-advice-reduce-count", h.state.adviceKey)
        assertEquals(PetalMark.TOO_MANY, h.lastMark)
        assertEquals(PetalStage.Degraded, h.stage)
    }

    @Test
    fun `zero count reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(PetalReason.COUNT_ZERO, h.state.reason)
        assertEquals("chrysopetal-count-zero", h.state.messageKey)
        assertEquals("chrysopetal-advice-set-count", h.state.adviceKey)
        assertEquals(0, h.state.perPetalAngle)
        assertEquals(0, h.state.petalWidth)
        assertEquals(PetalMark.COUNT_ZERO, h.lastMark)
        assertEquals(PetalStage.Empty, h.stage)
    }

    @Test
    fun `zero diameter reports empty key`() {
        val h = host()
        inspect(h, 12, 0)
        assertFalse(h.state.resolved)
        assertEquals(PetalReason.DIAMETER_ZERO, h.state.reason)
        assertEquals("chrysopetal-diameter-zero", h.state.messageKey)
        assertEquals("chrysopetal-advice-set-diameter", h.state.adviceKey)
        assertEquals(30, h.state.perPetalAngle)
        assertEquals(0, h.state.petalWidth)
        assertEquals(PetalMark.DIAMETER_ZERO, h.lastMark)
        assertEquals(PetalStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails with invalid code`() {
        val h = host()
        inspect(h, -1, 60)
        assertEquals(PetalMark.INVALID, h.lastMark)
        assertEquals("chrysopetal-invalid-input", h.lastHint)
        assertEquals(PetalStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 12, -1)
        assertEquals(PetalStage.Failed, h.stage)
        assertEquals(PetalMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 12, 60)
        h.dispatch(PetalEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(PetalStage.Empty, h.stage)
        assertEquals(PetalMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 12, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
    }

    @Test
    fun `reduce and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 30, 90)
        inspect(h, 0, 60)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 12, 60)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(12, h.state.petalCount)
        assertEquals(PetalStage.Failed, h.stage)
    }

    @Test
    fun `integer division truncates toward zero`() {
        val h = host()
        inspect(h, 7, 50)
        assertEquals(51, h.state.perPetalAngle)
        assertEquals(7, h.state.petalWidth)
        assertEquals(PetalStage.Ready, h.stage)
    }

    @Test
    fun `large petal count degrades with small angle`() {
        val h = host()
        inspect(h, 30, 90)
        assertEquals(12, h.state.perPetalAngle)
        assertEquals(3, h.state.petalWidth)
        assertTrue(h.state.needReduce)
        assertEquals(PetalStage.Degraded, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 12, 60)
        inspect(h, 25, 75)
        h.dispatch(PetalEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `medium ratio stays ready with concrete width`() {
        val h = host()
        inspect(h, 18, 90)
        assertEquals(20, h.state.perPetalAngle)
        assertEquals(5, h.state.petalWidth)
        assertFalse(h.state.needReduce)
        assertEquals(PetalStage.Ready, h.stage)
    }
}
