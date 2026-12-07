package io.legado.app.core.host.lilacblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丁香纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LilacblankHostTest {

    private fun host() = LilacblankHost()

    private fun inspect(h: LilacblankHost, flowerCount: Int, racemeLength: Int, racemeCount: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(flowerCount = flowerCount, racemeLength = racemeLength, racemeCount = racemeCount, nowMs = nowMs))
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
        inspect(h, 16, 20, 4)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.stateIndex)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("lilacblank-ready", h.state.messageKey)
        assertEquals("lilacblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `flower zero empty key and index one`() {
        val h = host()
        inspect(h, 0, 20, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("lilacblank-flower-zero", h.state.messageKey)
        assertEquals("lilacblank-advice-supply-flower", h.state.adviceKey)
        assertEquals(1, h.state.stateIndex)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `length invalid empty key and index two`() {
        val h = host()
        inspect(h, 16, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.LENGTH_INVALID, h.state.reason)
        assertEquals("lilacblank-length-invalid", h.state.messageKey)
        assertEquals("lilacblank-advice-set-length", h.state.adviceKey)
        assertEquals(2, h.state.stateIndex)
        assertEquals(BlankMark.LENGTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `raceme zero empty key and index three`() {
        val h = host()
        inspect(h, 16, 20, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.RACEME_ZERO, h.state.reason)
        assertEquals("lilacblank-raceme-zero", h.state.messageKey)
        assertEquals("lilacblank-advice-set-raceme", h.state.adviceKey)
        assertEquals(3, h.state.stateIndex)
        assertEquals(BlankMark.RACEME_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `flower zero wins over length zero`() {
        val h = host()
        inspect(h, 0, 0, 4)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(1, h.state.stateIndex)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `length invalid wins over raceme zero`() {
        val h = host()
        inspect(h, 16, 0, 0)
        assertEquals(BlankReason.LENGTH_INVALID, h.state.reason)
        assertEquals(2, h.state.stateIndex)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative flower count fails`() {
        val h = host()
        inspect(h, -1, 20, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("lilacblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 16, -1, 4)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative raceme count fails`() {
        val h = host()
        inspect(h, 16, 20, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 16, 20, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries ready count only`() {
        val h = host()
        inspect(h, 16, 20, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["flowerZeroCount"])
        assertEquals(0, snap["lengthInvalidCount"])
        assertEquals(0, snap["racemeZeroCount"])
    }

    @Test
    fun `three empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 20, 4)
        inspect(h, 16, 0, 4)
        inspect(h, 16, 20, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(1, h.stats.lengthInvalidCount)
        assertEquals(1, h.stats.racemeZeroCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 16, 20, 4)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(16, h.state.flowerCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready state keeps input echo`() {
        val h = host()
        inspect(h, 9, 18, 3)
        assertTrue(h.state.resolved)
        assertEquals(9, h.state.flowerCount)
        assertEquals(18, h.state.racemeLength)
        assertEquals(3, h.state.racemeCount)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 16, 20, 4)
        inspect(h, 0, 20, 4)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
