package io.legado.app.core.host.pomefruit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石榴纹籽格排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PomefruitHostTest {

    private fun host() = PomefruitHost()

    private fun inspect(h: PomefruitHost, diameter: Int, seeds: Int, nowMs: Long = 0L) {
        h.dispatch(FruitEvent.Inspect(fruitDiameter = diameter, seedCount = seeds, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FruitReason.READY, h.state.reason)
        assertEquals(FruitStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid inputs resolve ready with ready keys`() {
        val h = host()
        inspect(h, 20, 16)
        assertTrue(h.state.resolved)
        assertEquals(FruitReason.READY, h.state.reason)
        assertEquals("pomefruit-ready", h.state.messageKey)
        assertEquals("pomefruit-advice-none", h.state.adviceKey)
        assertEquals(FruitMark.READY, h.lastMark)
        assertEquals(FruitStage.Ready, h.stage)
    }

    @Test
    fun `perfect square gives full grid no leftover`() {
        val h = host()
        inspect(h, 30, 100)
        assertEquals(10, h.state.rows)
        assertEquals(10, h.state.cols)
        assertEquals(0, h.state.leftover)
        assertEquals(3, h.state.cellDiameter)
    }

    @Test
    fun `imperfect square keeps remainder`() {
        val h = host()
        inspect(h, 30, 101)
        assertEquals(10, h.state.rows)
        assertEquals(10, h.state.cols)
        assertEquals(1, h.state.leftover)
    }

    @Test
    fun `four seeds form two by two grid`() {
        val h = host()
        inspect(h, 20, 4)
        assertEquals(2, h.state.rows)
        assertEquals(2, h.state.cols)
        assertEquals(0, h.state.leftover)
    }

    @Test
    fun `fifteen seeds side three leftover six`() {
        val h = host()
        inspect(h, 20, 15)
        assertEquals(3, h.state.rows)
        assertEquals(3, h.state.cols)
        assertEquals(6, h.state.leftover)
    }

    @Test
    fun `cell diameter divides fruit diameter`() {
        val h = host()
        inspect(h, 20, 4)
        assertEquals(10, h.state.cellDiameter)
        assertFalse(h.state.dense)
    }

    @Test
    fun `dense when cell diameter one`() {
        val h = host()
        inspect(h, 3, 4)
        assertEquals(2, h.state.rows)
        assertEquals(1, h.state.cellDiameter)
        assertTrue(h.state.dense)
        assertEquals(FruitReason.DENSE, h.state.reason)
        assertEquals(FruitMark.DENSE, h.lastMark)
        assertEquals(FruitStage.Degraded, h.stage)
        assertEquals("pomefruit-dense", h.state.messageKey)
        assertEquals("pomefruit-advice-lower-seeds", h.state.adviceKey)
    }

    @Test
    fun `cell diameter two is not dense`() {
        val h = host()
        inspect(h, 4, 4)
        assertEquals(2, h.state.cellDiameter)
        assertFalse(h.state.dense)
        assertEquals(FruitStage.Ready, h.stage)
    }

    @Test
    fun `zero diameter reports empty zero`() {
        val h = host()
        inspect(h, 0, 16)
        assertFalse(h.state.resolved)
        assertEquals(FruitReason.EMPTY_ZERO, h.state.reason)
        assertEquals("pomefruit-empty-zero", h.state.messageKey)
        assertEquals("pomefruit-advice-set-fruit", h.state.adviceKey)
        assertEquals(FruitMark.EMPTY_ZERO, h.lastMark)
        assertEquals(FruitStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero seed count reports empty zero`() {
        val h = host()
        inspect(h, 20, 0)
        assertEquals(FruitReason.EMPTY_ZERO, h.state.reason)
        assertEquals(FruitMark.EMPTY_ZERO, h.lastMark)
        assertEquals(FruitStage.Empty, h.stage)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.cols)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, -1, 16)
        assertEquals(FruitMark.INVALID, h.lastMark)
        assertEquals("pomefruit-invalid-input", h.lastHint)
        assertEquals(FruitStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative seed count fails`() {
        val h = host()
        inspect(h, 20, -4)
        assertEquals(FruitStage.Failed, h.stage)
        assertEquals(FruitMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 20, 16)
        h.dispatch(FruitEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FruitStage.Empty, h.stage)
        assertEquals(FruitMark.READY, h.lastMark)
    }

    @Test
    fun `stats accumulate across inspects`() {
        val h = host()
        inspect(h, 3, 4)
        inspect(h, 0, 16)
        inspect(h, 20, 16)
        assertEquals(1, h.stats.denseCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 20, 16)
        inspect(h, -3, -2)
        assertTrue(h.state.resolved)
        assertEquals(20, h.state.fruitDiameter)
        assertEquals(16, h.state.seedCount)
        assertEquals(FruitStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 20, 16)
        inspect(h, 0, 16)
        h.dispatch(FruitEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot on ready carries stable keys`() {
        val h = host()
        inspect(h, 20, 16)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["denseCount"])
    }
}
