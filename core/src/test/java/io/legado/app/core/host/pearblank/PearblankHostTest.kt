package io.legado.app.core.host.pearblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 梨花纹压印空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PearblankHostTest {

    private fun host() = PearblankHost()

    private fun inspect(h: PearblankHost, code: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(code = code, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.UNKNOWN, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.emptyCount)
    }

    @Test
    fun `code one resolves petal zero keys`() {
        val h = host()
        inspect(h, 1)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.PETAL_ZERO, h.state.reason)
        assertEquals("pearblank-petal-zero", h.state.messageKey)
        assertEquals("pearblank-advice-set-petals", h.state.adviceKey)
        assertEquals(1, h.state.code)
        assertEquals(BlankMark.PETAL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `code two resolves diameter invalid keys`() {
        val h = host()
        inspect(h, 2)
        assertEquals(BlankReason.DIAMETER_INVALID, h.state.reason)
        assertEquals("pearblank-diameter-invalid", h.state.messageKey)
        assertEquals("pearblank-advice-check-diameter", h.state.adviceKey)
        assertEquals(2, h.state.code)
        assertEquals(BlankMark.DIAMETER_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `code three resolves flower zero keys`() {
        val h = host()
        inspect(h, 3)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("pearblank-flower-zero", h.state.messageKey)
        assertEquals("pearblank-advice-set-flowers", h.state.adviceKey)
        assertEquals(3, h.state.code)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `unknown code fails`() {
        val h = host()
        inspect(h, 9)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.UNKNOWN, h.state.reason)
        assertEquals("pearblank-unknown-code", h.state.messageKey)
        assertEquals("pearblank-advice-review-input", h.state.adviceKey)
        assertEquals(9, h.state.code)
        assertEquals(BlankMark.UNKNOWN, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(9, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `petal zero never resolves`() {
        val h = host()
        inspect(h, 1)
        assertFalse(h.state.resolved)
    }

    @Test
    fun `petal zero counter increments`() {
        val h = host()
        inspect(h, 1)
        assertEquals(1, h.stats.petalZeroCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.diameterInvalidCount)
        assertEquals(0, h.stats.flowerZeroCount)
    }

    @Test
    fun `diameter invalid counter increments`() {
        val h = host()
        inspect(h, 2)
        assertEquals(1, h.stats.diameterInvalidCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.petalZeroCount)
        assertEquals(0, h.stats.flowerZeroCount)
    }

    @Test
    fun `flower zero counter increments`() {
        val h = host()
        inspect(h, 3)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.petalZeroCount)
        assertEquals(0, h.stats.diameterInvalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 1)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.petalZeroCount)
    }

    @Test
    fun `event total accumulates`() {
        val h = host()
        inspect(h, 1)
        inspect(h, 2)
        inspect(h, 3)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `empty count accumulates across three states`() {
        val h = host()
        inspect(h, 1)
        inspect(h, 2)
        inspect(h, 3)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `snapshot petal zero key`() {
        val h = host()
        inspect(h, 1)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["petalZeroCount"])
        assertEquals(1, snap["eventTotal"])
    }

    @Test
    fun `snapshot diameter invalid key`() {
        val h = host()
        inspect(h, 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["diameterInvalidCount"])
        assertEquals(1, snap["emptyCount"])
    }

    @Test
    fun `snapshot flower zero key`() {
        val h = host()
        inspect(h, 3)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["flowerZeroCount"])
        assertEquals(1, snap["emptyCount"])
    }

    @Test
    fun `last hint matches diameter message`() {
        val h = host()
        inspect(h, 2)
        assertEquals("pearblank-diameter-invalid", h.lastHint)
    }

    @Test
    fun `unknown code hint recorded`() {
        val h = host()
        inspect(h, 7)
        assertEquals("pearblank-unknown-code", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `zero blank state stays empty stage`() {
        val h = host()
        inspect(h, 3)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.reasonCode)
    }
}
