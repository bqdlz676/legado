package io.legado.app.core.host.jasmineblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迎春纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class JasmineblankHostTest {

    private fun host() = JasmineblankHost()

    private fun inspect(h: JasmineblankHost, flowers: Int, length: Int, branches: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(flowerCount = flowers, branchLength = length, branchCount = branches, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal inputs resolve ready`() {
        val h = host()
        inspect(h, 6, 120, 4)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.flowerCount)
        assertEquals(120, h.state.branchLength)
        assertEquals(4, h.state.branchCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("jasmineblank-ready", h.state.messageKey)
        assertEquals("jasmineblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `flower zero reports empty key`() {
        val h = host()
        inspect(h, 0, 120, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("jasmineblank-flower-zero", h.state.messageKey)
        assertEquals("jasmineblank-advice-set-flowers", h.state.adviceKey)
        assertEquals(0, h.state.flowerCount)
        assertEquals(120, h.state.branchLength)
        assertEquals(4, h.state.branchCount)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `length zero reports illegal key`() {
        val h = host()
        inspect(h, 6, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.LENGTH_ILLEGAL, h.state.reason)
        assertEquals("jasmineblank-length-illegal", h.state.messageKey)
        assertEquals("jasmineblank-advice-set-length", h.state.adviceKey)
        assertEquals(6, h.state.flowerCount)
        assertEquals(0, h.state.branchLength)
        assertEquals(4, h.state.branchCount)
        assertEquals(BlankMark.LENGTH_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `branch zero reports empty key`() {
        val h = host()
        inspect(h, 6, 120, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.BRANCH_ZERO, h.state.reason)
        assertEquals("jasmineblank-branch-zero", h.state.messageKey)
        assertEquals("jasmineblank-advice-set-branches", h.state.adviceKey)
        assertEquals(6, h.state.flowerCount)
        assertEquals(120, h.state.branchLength)
        assertEquals(0, h.state.branchCount)
        assertEquals(BlankMark.BRANCH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative flower fails`() {
        val h = host()
        inspect(h, -1, 120, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("jasmineblank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 6, -5, 4)
        assertEquals(BlankMark.LENGTH_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.lengthIllegalCount)
    }

    @Test
    fun `negative branch fails`() {
        val h = host()
        inspect(h, 6, 120, -2)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `flower zero beats branch zero`() {
        val h = host()
        inspect(h, 0, 120, 0)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `flower zero beats length zero`() {
        val h = host()
        inspect(h, 0, 0, 4)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 120, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 6, 120, 4)
        inspect(h, 5, 90, 3)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 120, 4)
        inspect(h, 6, 120, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty count accumulates`() {
        val h = host()
        inspect(h, 0, 120, 4)
        inspect(h, 6, 120, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(1, h.stats.branchZeroCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 120, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["flowerZeroCount"])
        assertEquals(0, snap["lengthIllegalCount"])
        assertEquals(0, snap["branchZeroCount"])
    }
}
