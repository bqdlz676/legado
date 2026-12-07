package io.legado.app.core.host.plumblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梅纹压印·空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PlumblankHostTest {

    private fun host() = PlumblankHost()

    private fun inspect(h: PlumblankHost, flowers: Int, length: Int, segments: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(flowerCount = flowers, branchLength = length, segmentCount = segments, nowMs = nowMs))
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
    fun `valid inputs resolve ready with ready keys`() {
        val h = host()
        inspect(h, 5, 60, 4)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("plumblank-ready", h.state.messageKey)
        assertEquals("plumblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero flower reports flower zero key`() {
        val h = host()
        inspect(h, 0, 60, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("plumblank-flower-zero", h.state.messageKey)
        assertEquals("plumblank-advice-add-flower", h.state.adviceKey)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.flowerZeroCount)
    }

    @Test
    fun `negative branch length reports illegal key`() {
        val h = host()
        inspect(h, 5, -1, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.BRANCH_ILLEGAL, h.state.reason)
        assertEquals("plumblank-branch-illegal", h.state.messageKey)
        assertEquals("plumblank-advice-fix-branch", h.state.adviceKey)
        assertEquals(BlankMark.BRANCH_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.branchIllegalCount)
    }

    @Test
    fun `zero branch length reports illegal key`() {
        val h = host()
        inspect(h, 5, 0, 4)
        assertEquals(BlankReason.BRANCH_ILLEGAL, h.state.reason)
        assertEquals("plumblank-branch-illegal", h.state.messageKey)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.branchIllegalCount)
    }

    @Test
    fun `zero segment reports segment zero key`() {
        val h = host()
        inspect(h, 5, 60, 0)
        assertEquals(BlankReason.SEGMENT_ZERO, h.state.reason)
        assertEquals("plumblank-segment-zero", h.state.messageKey)
        assertEquals("plumblank-advice-add-segment", h.state.adviceKey)
        assertEquals(BlankMark.SEGMENT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.segmentZeroCount)
    }

    @Test
    fun `negative flower count fails`() {
        val h = host()
        inspect(h, -1, 60, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("plumblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative segment count fails`() {
        val h = host()
        inspect(h, 5, 60, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `branch illegal wins over flower and segment zero`() {
        val h = host()
        inspect(h, 0, -1, 0)
        assertEquals(BlankReason.BRANCH_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.BRANCH_ILLEGAL, h.lastMark)
    }

    @Test
    fun `flower zero wins over segment zero`() {
        val h = host()
        inspect(h, 0, 60, 0)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 5, 60, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 5, 60, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["flowerZeroCount"])
        assertEquals(0, snap["branchIllegalCount"])
        assertEquals(0, snap["segmentZeroCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 60, 4)
        inspect(h, 5, 60, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(1, h.stats.segmentZeroCount)
        assertEquals(0, h.stats.branchIllegalCount)
    }

    @Test
    fun `illegal counters accumulate across inspects`() {
        val h = host()
        inspect(h, 5, -1, 4)
        inspect(h, 5, 0, 4)
        assertEquals(2, h.stats.branchIllegalCount)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 5, 60, 4)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.flowerCount)
        assertEquals(60, h.state.branchLength)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes original inputs`() {
        val h = host()
        inspect(h, 7, 120, 6)
        assertEquals(7, h.state.flowerCount)
        assertEquals(120, h.state.branchLength)
        assertEquals(6, h.state.segmentCount)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 5, 60, 4)
        inspect(h, 0, 60, 4)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
