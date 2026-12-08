package io.legado.app.core.host.narcissusblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水仙纹空态归因纯 JVM 单测：正例（三项皆正）/ 边界（三态优先级、序号回传）/
 * 非法（三项分别为负、全负）三类齐，断言均为具体值。
 */
class NarcissusblankHostTest {

    private fun host() = NarcissusblankHost()

    private fun inspect(h: NarcissusblankHost, petals: Int, diameter: Int, flowers: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(petalCount = petals, flowerDiameter = diameter, flowerCount = flowers, nowMs = nowMs))
    }

    @Test
    fun `ready when all inputs positive`() {
        val h = host()
        inspect(h, 6, 90, 5)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("narcissusblank-ready", h.state.messageKey)
        assertEquals("narcissusblank-advice-none", h.state.adviceKey)
        assertTrue(h.state.resolved)
        assertFalse(h.state.blank)
        assertEquals(0, h.state.blankOrdinal)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `blank petal zero carries first ordinal`() {
        val h = host()
        inspect(h, 0, 90, 5)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals("narcissusblank-petal-zero", h.lastHint)
        assertEquals("narcissusblank-advice-add-petal", h.state.adviceKey)
        assertTrue(h.state.blank)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `blank diameter illegal carries second ordinal`() {
        val h = host()
        inspect(h, 6, 0, 5)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals("narcissusblank-diameter-illegal", h.lastHint)
        assertEquals("narcissusblank-advice-fix-diameter", h.state.adviceKey)
        assertTrue(h.state.blank)
        assertEquals(2, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `blank flower zero carries third ordinal`() {
        val h = host()
        inspect(h, 6, 90, 0)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals("narcissusblank-flower-zero", h.lastHint)
        assertEquals("narcissusblank-advice-add-flower", h.state.adviceKey)
        assertTrue(h.state.blank)
        assertEquals(3, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `priority petal zero wins all zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `failed when petal count negative`() {
        val h = host()
        inspect(h, -1, 90, 5)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("narcissusblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when flower diameter negative`() {
        val h = host()
        inspect(h, 6, -1, 5)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when flower count negative`() {
        val h = host()
        inspect(h, 6, 90, -1)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative all inputs still failed`() {
        val h = host()
        inspect(h, -2, -3, -4)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `petal zero stats counters`() {
        val h = host()
        inspect(h, 0, 30, 2)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(0, h.stats.diameterIllegalCount)
        assertEquals(0, h.stats.flowerZeroCount)
    }

    @Test
    fun `diameter illegal stats counters`() {
        val h = host()
        inspect(h, 5, 0, 2)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.diameterIllegalCount)
        assertEquals(0, h.stats.petalZeroCount)
    }

    @Test
    fun `flower zero stats counters`() {
        val h = host()
        inspect(h, 5, 30, 0)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(0, h.stats.diameterIllegalCount)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 6, 90, 5)
        h.dispatch(BlankEvent.Reset)
        assertEquals(0, h.state.blankOrdinal)
        assertFalse(h.state.blank)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready leaves blank flag false`() {
        val h = host()
        inspect(h, 8, 120, 6)
        assertFalse(h.state.blank)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `empty state does not resolve`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
    }
}
