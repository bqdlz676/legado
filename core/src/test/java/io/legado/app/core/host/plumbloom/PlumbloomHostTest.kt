package io.legado.app.core.host.plumbloom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梅纹压印·花距排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PlumbloomHostTest {

    private fun host() = PlumbloomHost()

    private fun inspect(h: PlumbloomHost, flowers: Int, length: Int, nowMs: Long = 0L) {
        h.dispatch(BloomEvent.Inspect(flowerCount = flowers, branchLength = length, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BloomReason.READY, h.state.reason)
        assertEquals(BloomStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `spacious spacing resolves ready`() {
        val h = host()
        inspect(h, 5, 60)
        assertTrue(h.state.resolved)
        assertEquals(12, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(BloomReason.READY, h.state.reason)
        assertEquals("plumbloom-ready", h.state.messageKey)
        assertEquals("plumbloom-advice-none", h.state.adviceKey)
        assertEquals(BloomMark.READY, h.lastMark)
        assertEquals(BloomStage.Ready, h.stage)
    }

    @Test
    fun `dense spacing degrades with reduce advice`() {
        val h = host()
        inspect(h, 11, 60)
        assertFalse(h.state.resolved)
        assertEquals(5, h.state.spacing)
        assertEquals(5, h.state.remainder)
        assertTrue(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(BloomReason.TOO_DENSE, h.state.reason)
        assertEquals("plumbloom-too-dense", h.state.messageKey)
        assertEquals("plumbloom-advice-reduce-flower", h.state.adviceKey)
        assertEquals(BloomMark.TOO_DENSE, h.lastMark)
        assertEquals(BloomStage.Degraded, h.stage)
    }

    @Test
    fun `spacing at boundary six does not reduce`() {
        val h = host()
        inspect(h, 10, 60)
        assertFalse(h.state.needReduce)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(BloomStage.Ready, h.stage)
    }

    @Test
    fun `spacing just under six reduces`() {
        val h = host()
        inspect(h, 5, 25)
        assertTrue(h.state.needReduce)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(4, h.state.advisedCount)
        assertEquals(BloomStage.Degraded, h.stage)
    }

    @Test
    fun `remainder echoes modulo division`() {
        val h = host()
        inspect(h, 4, 25)
        assertEquals(6, h.state.spacing)
        assertEquals(1, h.state.remainder)
        assertEquals(BloomStage.Ready, h.stage)
    }

    @Test
    fun `zero flower reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(BloomReason.NO_FLOWER, h.state.reason)
        assertEquals("plumbloom-no-flower", h.state.messageKey)
        assertEquals("plumbloom-advice-add-flower", h.state.adviceKey)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(BloomMark.NO_FLOWER, h.lastMark)
        assertEquals(BloomStage.Empty, h.stage)
    }

    @Test
    fun `negative flower count fails`() {
        val h = host()
        inspect(h, -1, 60)
        assertEquals(BloomMark.INVALID, h.lastMark)
        assertEquals("plumbloom-invalid-input", h.lastHint)
        assertEquals(BloomStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative branch length fails`() {
        val h = host()
        inspect(h, 5, -1)
        assertEquals(BloomStage.Failed, h.stage)
        assertEquals(BloomMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 5, 60)
        h.dispatch(BloomEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BloomStage.Empty, h.stage)
        assertEquals(BloomMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 5, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
    }

    @Test
    fun `dense and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 11, 60)
        inspect(h, 0, 60)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 5, 60)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.flowerCount)
        assertEquals(60, h.state.branchLength)
        assertEquals(BloomStage.Failed, h.stage)
    }

    @Test
    fun `advised count uses integer division`() {
        val h = host()
        inspect(h, 3, 25)
        assertEquals(4, h.state.advisedCount)
        assertEquals(8, h.state.spacing)
        assertEquals(1, h.state.remainder)
        assertEquals(BloomStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 5, 60)
        inspect(h, 11, 60)
        h.dispatch(BloomEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
