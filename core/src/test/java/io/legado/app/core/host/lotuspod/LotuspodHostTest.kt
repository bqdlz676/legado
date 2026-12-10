package io.legado.app.core.host.lotuspod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 莲纹压印·瓣距排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LotuspodHostTest {

    private fun host() = LotuspodHost()

    private fun inspect(h: LotuspodHost, count: Int, diameter: Int, nowMs: Long = 0L) {
        h.dispatch(PodEvent.Inspect(petalCount = count, flowerDiameter = diameter, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(PodReason.READY, h.state.reason)
        assertEquals(PodStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `fourteen petals angle boundary stays ready`() {
        val h = host()
        inspect(h, 14, 100)
        assertTrue(h.state.resolved)
        assertEquals(25, h.state.perPetalAngle)
        assertEquals(10, h.state.angleRemainder)
        assertEquals(50, h.state.petalLength)
        assertFalse(h.state.needDouble)
        assertEquals(PodReason.READY, h.state.reason)
        assertEquals("lotuspod-ready", h.state.messageKey)
        assertEquals("lotuspod-advice-none", h.state.adviceKey)
        assertEquals(PodMark.READY, h.lastMark)
        assertEquals(PodStage.Ready, h.stage)
    }

    @Test
    fun `thirteen petals degrades to double layer`() {
        val h = host()
        inspect(h, 13, 100)
        assertFalse(h.state.resolved)
        assertEquals(27, h.state.perPetalAngle)
        assertEquals(9, h.state.angleRemainder)
        assertTrue(h.state.needDouble)
        assertEquals(PodReason.DOUBLE_NEEDED, h.state.reason)
        assertEquals("lotuspod-double-needed", h.state.messageKey)
        assertEquals("lotuspod-advice-second-layer", h.state.adviceKey)
        assertEquals(PodMark.DOUBLE_NEEDED, h.lastMark)
        assertEquals(PodStage.Degraded, h.stage)
    }

    @Test
    fun `twelve petals angle thirty needs double`() {
        val h = host()
        inspect(h, 12, 100)
        assertEquals(30, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertTrue(h.state.needDouble)
        assertEquals(PodStage.Degraded, h.stage)
    }

    @Test
    fun `eighteen petals ready single layer`() {
        val h = host()
        inspect(h, 18, 100)
        assertTrue(h.state.resolved)
        assertEquals(20, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertFalse(h.state.needDouble)
        assertEquals(PodStage.Ready, h.stage)
    }

    @Test
    fun `zero petals reports empty key`() {
        val h = host()
        inspect(h, 0, 80)
        assertFalse(h.state.resolved)
        assertEquals(PodReason.PETAL_ZERO, h.state.reason)
        assertEquals("lotuspod-petal-zero", h.state.messageKey)
        assertEquals("lotuspod-advice-add-petal", h.state.adviceKey)
        assertEquals(40, h.state.petalLength)
        assertEquals(15, h.state.advisedCount)
        assertFalse(h.state.needDouble)
        assertEquals(PodMark.PETAL_ZERO, h.lastMark)
        assertEquals(PodStage.Empty, h.stage)
    }

    @Test
    fun `negative petals fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(PodMark.INVALID, h.lastMark)
        assertEquals("lotuspod-invalid-input", h.lastHint)
        assertEquals(PodStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 10, -1)
        assertEquals(PodStage.Failed, h.stage)
        assertEquals(PodMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero diameter fails with zero code`() {
        val h = host()
        inspect(h, 10, 0)
        assertEquals(PodMark.INVALID, h.lastMark)
        assertEquals("lotuspod-diameter-zero", h.lastHint)
        assertEquals(PodStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
    }

    @Test
    fun `petal length equals radius by integer division`() {
        val h = host()
        inspect(h, 16, 99)
        assertEquals(49, h.state.petalLength)
        assertEquals(22, h.state.perPetalAngle)
        assertEquals(8, h.state.angleRemainder)
        assertEquals(PodStage.Ready, h.stage)
    }

    @Test
    fun `advised count keeps single layer minimum`() {
        val h = host()
        inspect(h, 18, 100)
        assertEquals(15, h.state.advisedCount)
    }

    @Test
    fun `one petal wraps full circle and degrades`() {
        val h = host()
        inspect(h, 1, 100)
        assertEquals(360, h.state.perPetalAngle)
        assertEquals(0, h.state.angleRemainder)
        assertTrue(h.state.needDouble)
        assertEquals(PodStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 14, 100)
        h.dispatch(PodEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(PodStage.Empty, h.stage)
        assertEquals(PodMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 14, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["doubleNeededCount"])
    }

    @Test
    fun `double and zero counters accumulate across inspects`() {
        val h = host()
        inspect(h, 12, 100)
        inspect(h, 0, 100)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.doubleNeededCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 14, 100)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(14, h.state.petalCount)
        assertEquals(PodStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 14, 100)
        inspect(h, 12, 100)
        h.dispatch(PodEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
