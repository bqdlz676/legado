package io.legado.app.core.host.cassiablank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 木犀纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CassiablankHostTest {

    private fun host() = CassiablankHost()

    private fun inspect(h: CassiablankHost, seeds: Int, diameter: Int, clusters: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(seedCount = seeds, flowerDiameter = diameter, clusterCount = clusters, nowMs = nowMs))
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
    fun `positive inputs resolve ready`() {
        val h = host()
        inspect(h, 6, 40, 4)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.seedCount)
        assertEquals(40, h.state.flowerDiameter)
        assertEquals(4, h.state.clusterCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("cassiablank-ready", h.state.messageKey)
        assertEquals("cassiablank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `seed zero reports count zero empty key`() {
        val h = host()
        inspect(h, 0, 40, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals("cassiablank-count-zero", h.state.messageKey)
        assertEquals("cassiablank-advice-set-count", h.state.adviceKey)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `cluster zero reports cluster zero empty key`() {
        val h = host()
        inspect(h, 6, 40, 0)
        assertEquals(BlankReason.CLUSTER_ZERO, h.state.reason)
        assertEquals("cassiablank-cluster-zero", h.state.messageKey)
        assertEquals("cassiablank-advice-set-clusters", h.state.adviceKey)
        assertEquals(BlankMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative diameter reports illegal failed`() {
        val h = host()
        inspect(h, 6, -1, 4)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals("cassiablank-diameter-illegal", h.state.messageKey)
        assertEquals("cassiablank-advice-check-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative seed fails as invalid`() {
        val h = host()
        inspect(h, -2, 40, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("cassiablank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative cluster fails as invalid`() {
        val h = host()
        inspect(h, 6, 40, -3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `invalid negative seed beats diameter illegal`() {
        val h = host()
        inspect(h, -1, -2, 3)
        assertEquals(BlankReason.INVALID, h.state.reason)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `diameter illegal beats seed zero`() {
        val h = host()
        inspect(h, 0, -1, 3)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `seed zero beats cluster zero`() {
        val h = host()
        inspect(h, 0, 40, 0)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero diameter is legal and resolves ready`() {
        val h = host()
        inspect(h, 6, 0, 4)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 40, 4)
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
        inspect(h, 6, 40, 4)
        inspect(h, 9, 30, 2)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty counts accumulate by kind`() {
        val h = host()
        inspect(h, 0, 40, 4)
        inspect(h, 6, 40, 0)
        assertEquals(1, h.stats.countZeroCount)
        assertEquals(1, h.stats.clusterZeroCount)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 40, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["clusterZeroCount"])
        assertEquals(0, snap["diameterIllegalCount"])
    }
}
