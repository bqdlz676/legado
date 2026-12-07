package io.legado.app.core.host.mallowblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 葵纹空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MallowblankHostTest {

    private fun host() = MallowblankHost()

    private fun inspect(h: MallowblankHost, petals: Int, diameter: Int, flowers: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = petals, flowerDiameter = diameter, flowerCount = flowers, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `all positive resolves ready`() {
        val h = host()
        inspect(h, 6, 12, 3)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("mallowblank-ready", h.state.messageKey)
        assertEquals("mallowblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero petals reports petal empty`() {
        val h = host()
        inspect(h, 0, 12, 3)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("mallowblank-petal-zero", h.state.messageKey)
        assertEquals("mallowblank-advice-add-petals", h.state.adviceKey)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero diameter reports invalid empty`() {
        val h = host()
        inspect(h, 6, 0, 3)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_INVALID, h.state.reason)
        assertEquals("mallowblank-diameter-invalid", h.state.messageKey)
        assertEquals("mallowblank-advice-set-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero flowers reports flower empty`() {
        val h = host()
        inspect(h, 6, 12, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("mallowblank-flower-zero", h.state.messageKey)
        assertEquals("mallowblank-advice-add-flowers", h.state.adviceKey)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `petal zero wins priority over other zeros`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative petals fails`() {
        val h = host()
        inspect(h, -1, 12, 3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("mallowblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 6, -1, 3)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative flowers fails`() {
        val h = host()
        inspect(h, 6, 12, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `empty resolution stays unresolved`() {
        val h = host()
        inspect(h, 0, 12, 3)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.petalCount)
        assertEquals(12, h.state.flowerDiameter)
        assertEquals(3, h.state.flowerCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 6, 12, 3)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only ready count`() {
        val h = host()
        inspect(h, 6, 12, 3)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diameterInvalidCount"])
        assertEquals(0, snap["flowerZeroCount"])
    }

    @Test
    fun `three empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 12, 3)
        inspect(h, 6, 0, 3)
        inspect(h, 6, 12, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(1, h.stats.diameterInvalidCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 6, 12, 3)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.petalCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready keys carry no advice`() {
        val h = host()
        inspect(h, 8, 16, 4)
        assertEquals("mallowblank-ready", h.state.messageKey)
        assertEquals("mallowblank-advice-none", h.state.adviceKey)
        assertTrue(h.state.resolved)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 6, 12, 3)
        inspect(h, 0, 12, 3)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
