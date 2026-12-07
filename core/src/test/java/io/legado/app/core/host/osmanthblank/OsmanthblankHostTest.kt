package io.legado.app.core.host.osmanthblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桂花纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OsmanthblankHostTest {

    private fun host() = OsmanthblankHost()

    private fun inspect(h: OsmanthblankHost, clusterCount: Int, grainSize: Int, branchCount: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(clusterCount = clusterCount, grainSize = grainSize, branchCount = branchCount, nowMs = nowMs))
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
        inspect(h, 16, 4, 4)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.stateIndex)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("osmanthblank-ready", h.state.messageKey)
        assertEquals("osmanthblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `cluster zero empty key and index one`() {
        val h = host()
        inspect(h, 0, 4, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.CLUSTER_ZERO, h.state.reason)
        assertEquals("osmanthblank-cluster-zero", h.state.messageKey)
        assertEquals("osmanthblank-advice-add-cluster", h.state.adviceKey)
        assertEquals(1, h.state.stateIndex)
        assertEquals(BlankMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `grain invalid empty key and index two`() {
        val h = host()
        inspect(h, 16, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.GRAIN_INVALID, h.state.reason)
        assertEquals("osmanthblank-grain-invalid", h.state.messageKey)
        assertEquals("osmanthblank-advice-set-grain", h.state.adviceKey)
        assertEquals(2, h.state.stateIndex)
        assertEquals(BlankMark.GRAIN_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `branch zero empty key and index three`() {
        val h = host()
        inspect(h, 16, 4, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.BRANCH_ZERO, h.state.reason)
        assertEquals("osmanthblank-branch-zero", h.state.messageKey)
        assertEquals("osmanthblank-advice-add-branch", h.state.adviceKey)
        assertEquals(3, h.state.stateIndex)
        assertEquals(BlankMark.BRANCH_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `cluster zero wins over grain zero`() {
        val h = host()
        inspect(h, 0, 0, 4)
        assertEquals(BlankReason.CLUSTER_ZERO, h.state.reason)
        assertEquals(1, h.state.stateIndex)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `grain invalid wins over branch zero`() {
        val h = host()
        inspect(h, 16, 0, 0)
        assertEquals(BlankReason.GRAIN_INVALID, h.state.reason)
        assertEquals(2, h.state.stateIndex)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative cluster fails`() {
        val h = host()
        inspect(h, -1, 4, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("osmanthblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative grain fails`() {
        val h = host()
        inspect(h, 16, -1, 4)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative branch fails`() {
        val h = host()
        inspect(h, 16, 4, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 16, 4, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries ready count only`() {
        val h = host()
        inspect(h, 16, 4, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["clusterZeroCount"])
        assertEquals(0, snap["grainInvalidCount"])
        assertEquals(0, snap["branchZeroCount"])
    }

    @Test
    fun `three empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 4, 4)
        inspect(h, 16, 0, 4)
        inspect(h, 16, 4, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.clusterZeroCount)
        assertEquals(1, h.stats.grainInvalidCount)
        assertEquals(1, h.stats.branchZeroCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 16, 4, 4)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(16, h.state.clusterCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready state keeps input echo`() {
        val h = host()
        inspect(h, 9, 6, 3)
        assertTrue(h.state.resolved)
        assertEquals(9, h.state.clusterCount)
        assertEquals(6, h.state.grainSize)
        assertEquals(3, h.state.branchCount)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 16, 4, 4)
        inspect(h, 0, 4, 4)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
