package io.legado.app.core.host.wisterblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 紫藤空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WisterblankHostTest {

    private fun host() = WisterblankHost()

    private fun inspect(h: WisterblankHost, clusters: Int, length: Int, flowers: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(clusterCount = clusters, clusterLength = length, flowerCount = flowers, nowMs = nowMs))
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
    fun `all valid inputs resolve ready`() {
        val h = host()
        inspect(h, 6, 60, 5)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.clusterCount)
        assertEquals(60, h.state.clusterLength)
        assertEquals(5, h.state.flowerCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("wisterblank-ready", h.state.messageKey)
        assertEquals("wisterblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero cluster reports cluster zero key`() {
        val h = host()
        inspect(h, 0, 60, 5)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.CLUSTER_ZERO, h.state.reason)
        assertEquals("wisterblank-cluster-zero", h.state.messageKey)
        assertEquals("wisterblank-advice-set-clusters", h.state.adviceKey)
        assertEquals(BlankMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero length reports length invalid`() {
        val h = host()
        inspect(h, 6, 0, 5)
        assertEquals(BlankReason.LENGTH_INVALID, h.state.reason)
        assertEquals("wisterblank-length-invalid", h.state.messageKey)
        assertEquals("wisterblank-advice-set-length", h.state.adviceKey)
        assertEquals(BlankMark.LENGTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `over max length reports length invalid`() {
        val h = host()
        inspect(h, 6, 1001, 5)
        assertEquals(BlankReason.LENGTH_INVALID, h.state.reason)
        assertEquals("wisterblank-length-invalid", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero flower reports flower zero key`() {
        val h = host()
        inspect(h, 6, 60, 0)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("wisterblank-flower-zero", h.state.messageKey)
        assertEquals("wisterblank-advice-set-flowers", h.state.adviceKey)
        assertEquals(BlankMark.FLOWER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative cluster fails`() {
        val h = host()
        inspect(h, -1, 60, 5)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("wisterblank-invalid-input", h.lastHint)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 6, -1, 5)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative flower fails`() {
        val h = host()
        inspect(h, 6, 60, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `cluster zero takes priority over length invalid`() {
        val h = host()
        inspect(h, 0, 0, 5)
        assertEquals(BlankReason.CLUSTER_ZERO, h.state.reason)
        assertEquals(BlankMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `length invalid takes priority over flower zero`() {
        val h = host()
        inspect(h, 6, 0, 0)
        assertEquals(BlankReason.LENGTH_INVALID, h.state.reason)
        assertEquals(BlankMark.LENGTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 6, 60, 5)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 6, 60, 5)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["clusterZeroCount"])
        assertEquals(0, snap["lengthInvalidCount"])
        assertEquals(0, snap["flowerZeroCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 60, 5)
        inspect(h, 6, 60, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.clusterZeroCount)
        assertEquals(1, h.stats.flowerZeroCount)
        assertEquals(0, h.stats.lengthInvalidCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 6, 60, 5)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.clusterCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 6, 60, 5)
        inspect(h, 0, 60, 5)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
