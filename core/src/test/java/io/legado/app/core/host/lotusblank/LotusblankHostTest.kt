package io.legado.app.core.host.lotusblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 莲纹压印·空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LotusblankHostTest {

    private fun host() = LotusblankHost()

    private fun inspect(h: LotusblankHost, petals: Int, diameter: Int, layers: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = petals, flowerDiameter = diameter, layerCount = layers, nowMs = nowMs))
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
    fun `all valid resolves ready`() {
        val h = host()
        inspect(h, 8, 100, 3)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("lotusblank-ready", h.state.messageKey)
        assertEquals("lotusblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `petal zero reports empty advice`() {
        val h = host()
        inspect(h, 0, 100, 3)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("lotusblank-petal-zero", h.state.messageKey)
        assertEquals("lotusblank-advice-add-petal", h.state.adviceKey)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `layer zero reports empty advice`() {
        val h = host()
        inspect(h, 8, 100, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.LAYER_ZERO, h.state.reason)
        assertEquals("lotusblank-layer-zero", h.state.messageKey)
        assertEquals("lotusblank-advice-add-layer", h.state.adviceKey)
        assertEquals(BlankMark.LAYER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `diameter illegal fails with fix advice`() {
        val h = host()
        inspect(h, 8, 0, 3)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals("lotusblank-diameter-illegal", h.state.messageKey)
        assertEquals("lotusblank-advice-fix-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
    }

    @Test
    fun `negative petals fails`() {
        val h = host()
        inspect(h, -1, 100, 3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("lotusblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, 8, -1, 3)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative layer fails`() {
        val h = host()
        inspect(h, 8, 100, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `diameter illegal wins over petal zero`() {
        val h = host()
        inspect(h, 0, 0, 3)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `petal zero wins over layer zero`() {
        val h = host()
        inspect(h, 0, 100, 0)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `message and advice keys are concrete`() {
        val h = host()
        inspect(h, 0, 100, 3)
        assertEquals("lotusblank-petal-zero", h.state.messageKey)
        assertEquals("lotusblank-advice-add-petal", h.state.adviceKey)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 8, 100, 3)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 8, 100, 3)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["petalZeroCount"])
        assertEquals(0, snap["diameterIllegalCount"])
        assertEquals(0, snap["layerZeroCount"])
    }

    @Test
    fun `zero and illegal counters accumulate`() {
        val h = host()
        inspect(h, 0, 100, 3)
        inspect(h, 8, 0, 3)
        inspect(h, 8, 100, 0)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(1, h.stats.diameterIllegalCount)
        assertEquals(1, h.stats.layerZeroCount)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 8, 100, 3)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(8, h.state.petalCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `diameter below zero fails invalid`() {
        val h = host()
        inspect(h, 8, -5, 3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("lotusblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 8, 100, 3)
        inspect(h, 0, 100, 3)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
