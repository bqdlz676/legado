package io.legado.app.core.host.osmanthform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桂花纹簇形排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OsmanthformHostTest {

    private fun host() = OsmanthformHost()

    private fun inspect(h: OsmanthformHost, clusterCount: Int, grainSize: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(clusterCount = clusterCount, grainSize = grainSize, nowMs = nowMs))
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
    fun `sixteen grains square resolves ready`() {
        val h = host()
        inspect(h, 16, 4)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.rows)
        assertEquals(4, h.state.cols)
        assertEquals(8, h.state.clusterDiameter)
        assertEquals(4, h.state.hStep)
        assertEquals(4, h.state.vStep)
        assertFalse(h.state.reduceGrains)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("osmanthform-ready", h.state.messageKey)
        assertEquals("osmanthform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `two grains degrades and reduces`() {
        val h = host()
        inspect(h, 2, 4)
        assertFalse(h.state.resolved)
        assertEquals(2, h.state.rows)
        assertEquals(1, h.state.cols)
        assertEquals(8, h.state.hStep)
        assertEquals(2, h.state.vStep)
        assertTrue(h.state.reduceGrains)
        assertEquals(FormReason.REDUCE, h.state.reason)
        assertEquals("osmanthform-reduce-grains", h.state.messageKey)
        assertEquals("osmanthform-advice-cut-cluster", h.state.adviceKey)
        assertEquals(FormMark.REDUCE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `five grains degrades with truncated vertical step`() {
        val h = host()
        inspect(h, 5, 4)
        assertEquals(3, h.state.rows)
        assertEquals(2, h.state.cols)
        assertEquals(6, h.state.hStep)
        assertEquals(2, h.state.vStep)
        assertTrue(h.state.reduceGrains)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `four grains square ready`() {
        val h = host()
        inspect(h, 4, 4)
        assertEquals(2, h.state.rows)
        assertEquals(2, h.state.cols)
        assertEquals(4, h.state.hStep)
        assertEquals(4, h.state.vStep)
        assertFalse(h.state.reduceGrains)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `nine grains square ready`() {
        val h = host()
        inspect(h, 9, 4)
        assertEquals(3, h.state.rows)
        assertEquals(3, h.state.cols)
        assertEquals(4, h.state.hStep)
        assertEquals(4, h.state.vStep)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `one grain diameter echoes twice grain size`() {
        val h = host()
        inspect(h, 1, 6)
        assertEquals(1, h.state.rows)
        assertEquals(1, h.state.cols)
        assertEquals(12, h.state.clusterDiameter)
        assertEquals(6, h.state.hStep)
        assertEquals(6, h.state.vStep)
        assertFalse(h.state.reduceGrains)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `three grains boundary equal step ready`() {
        val h = host()
        inspect(h, 3, 4)
        assertEquals(2, h.state.rows)
        assertEquals(2, h.state.cols)
        assertEquals(4, h.state.hStep)
        assertEquals(4, h.state.vStep)
        assertFalse(h.state.reduceGrains)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `zero cluster reports empty key`() {
        val h = host()
        inspect(h, 0, 4)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.CLUSTER_ZERO, h.state.reason)
        assertEquals("osmanthform-cluster-zero", h.state.messageKey)
        assertEquals("osmanthform-advice-add-cluster", h.state.adviceKey)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.cols)
        assertEquals(FormMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `zero grain fails with invalid code`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("osmanthform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative cluster fails`() {
        val h = host()
        inspect(h, -1, 4)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative grain fails`() {
        val h = host()
        inspect(h, 4, -1)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 16, 4)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries ready count only`() {
        val h = host()
        inspect(h, 16, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
    }

    @Test
    fun `reduce and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 2, 4)
        inspect(h, 0, 4)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 16, 4)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(16, h.state.clusterCount)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `integer division truncates vertical step toward zero`() {
        val h = host()
        inspect(h, 5, 4)
        assertEquals(8 / 3, h.state.vStep)
        assertTrue(h.state.reduceGrains)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 16, 4)
        inspect(h, 2, 4)
        h.dispatch(FormEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
