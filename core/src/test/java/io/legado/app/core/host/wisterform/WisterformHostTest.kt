package io.legado.app.core.host.wisterform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 紫藤花串垂距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WisterformHostTest {

    private fun host() = WisterformHost()

    private fun inspect(h: WisterformHost, clusters: Int, length: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(clusterCount = clusters, clusterLength = length, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `sparse clusters resolve ready`() {
        val h = host()
        inspect(h, 4, 60)
        assertTrue(h.state.resolved)
        assertEquals(15, h.state.hangDropPerCluster)
        assertEquals(12, h.state.intraFlowerGap)
        assertFalse(h.state.overDense)
        assertEquals(5, h.state.advisedClusterCount)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("wisterform-ready", h.state.messageKey)
        assertEquals("wisterform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `dense clusters degrade with cut advice`() {
        val h = host()
        inspect(h, 10, 60)
        assertFalse(h.state.resolved)
        assertEquals(6, h.state.hangDropPerCluster)
        assertEquals(12, h.state.intraFlowerGap)
        assertTrue(h.state.overDense)
        assertEquals(5, h.state.advisedClusterCount)
        assertEquals(FormReason.DENSE, h.state.reason)
        assertEquals("wisterform-dense", h.state.messageKey)
        assertEquals("wisterform-advice-cut-clusters", h.state.adviceKey)
        assertEquals(FormMark.DENSE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `drop equal to diameter boundary is not dense`() {
        val h = host()
        inspect(h, 5, 60)
        assertFalse(h.state.overDense)
        assertEquals(12, h.state.hangDropPerCluster)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `drop just under diameter is dense`() {
        val h = host()
        inspect(h, 6, 60)
        assertTrue(h.state.overDense)
        assertEquals(10, h.state.hangDropPerCluster)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `zero cluster reports empty key`() {
        val h = host()
        inspect(h, 0, 60)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.CLUSTER_ZERO, h.state.reason)
        assertEquals("wisterform-cluster-zero", h.state.messageKey)
        assertEquals("wisterform-advice-set-clusters", h.state.adviceKey)
        assertEquals(FormMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `zero length reports length invalid`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(FormReason.LENGTH_INVALID, h.state.reason)
        assertEquals("wisterform-length-invalid", h.state.messageKey)
        assertEquals("wisterform-advice-set-length", h.state.adviceKey)
        assertEquals(FormMark.LENGTH_INVALID, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `over max length reports length invalid`() {
        val h = host()
        inspect(h, 4, 1001)
        assertEquals(FormReason.LENGTH_INVALID, h.state.reason)
        assertEquals("wisterform-length-invalid", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative cluster fails`() {
        val h = host()
        inspect(h, -1, 60)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("wisterform-invalid-input", h.lastHint)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        inspect(h, 4, -1)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `advised cluster count floors to one`() {
        val h = host()
        inspect(h, 2, 5)
        assertTrue(h.state.overDense)
        assertEquals(1, h.state.advisedClusterCount)
        assertEquals(2, h.state.hangDropPerCluster)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 60)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 4, 60)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["denseCount"])
        assertEquals(4, snap["clusterTotal"])
        assertEquals(60, snap["lengthTotal"])
        assertEquals(15, snap["dropTotal"])
    }

    @Test
    fun `dense and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 10, 60)
        inspect(h, 0, 60)
        assertEquals(1, h.stats.denseCount)
        assertEquals(1, h.stats.emptyCount)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.CLUSTER_ZERO, h.state.reason)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 60)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.clusterCount)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 60)
        inspect(h, 10, 60)
        h.dispatch(FormEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
