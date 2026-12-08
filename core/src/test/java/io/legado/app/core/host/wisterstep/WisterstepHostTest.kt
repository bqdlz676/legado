package io.legado.app.core.host.wisterstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 紫藤串列间距纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WisterstepHostTest {

    private fun host() = WisterstepHost()

    private fun adjust(h: WisterstepHost, clusters: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Adjust(clusterCount = clusters, frameWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ready spacing leaves zero remainder`() {
        val h = host()
        adjust(h, 4, 120)
        assertTrue(h.state.resolved)
        assertEquals(30, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needReduce)
        assertEquals(15, h.state.advisedCount)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("wisterstep-ready", h.state.messageKey)
        assertEquals("wisterstep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `tight spacing degrades with cut advice`() {
        val h = host()
        adjust(h, 20, 120)
        assertFalse(h.state.resolved)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertTrue(h.state.needReduce)
        assertEquals(15, h.state.advisedCount)
        assertEquals(StepReason.REDUCE, h.state.reason)
        assertEquals("wisterstep-need-reduce", h.state.messageKey)
        assertEquals("wisterstep-advice-cut-clusters", h.state.adviceKey)
        assertEquals(StepMark.REDUCE, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `spacing equal to boundary eight does not reduce`() {
        val h = host()
        adjust(h, 8, 64)
        assertFalse(h.state.needReduce)
        assertEquals(8, h.state.spacing)
        assertEquals(0, h.state.remainder)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `spacing seven reduces with leftover remainder`() {
        val h = host()
        adjust(h, 8, 63)
        assertTrue(h.state.needReduce)
        assertEquals(7, h.state.spacing)
        assertEquals(7, h.state.remainder)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero cluster reports empty key`() {
        val h = host()
        adjust(h, 0, 120)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.CLUSTER_ZERO, h.state.reason)
        assertEquals("wisterstep-cluster-zero", h.state.messageKey)
        assertEquals("wisterstep-advice-set-clusters", h.state.adviceKey)
        assertEquals(StepMark.CLUSTER_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero width reports width zero`() {
        val h = host()
        adjust(h, 4, 0)
        assertEquals(StepReason.WIDTH_ZERO, h.state.reason)
        assertEquals("wisterstep-width-zero", h.state.messageKey)
        assertEquals("wisterstep-advice-set-width", h.state.adviceKey)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative cluster fails`() {
        val h = host()
        adjust(h, -1, 120)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("wisterstep-invalid-input", h.lastHint)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        adjust(h, 4, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `remainder recorded when division does not divide evenly`() {
        val h = host()
        adjust(h, 3, 20)
        assertEquals(6, h.state.spacing)
        assertEquals(2, h.state.remainder)
        assertTrue(h.state.needReduce)
    }

    @Test
    fun `advised count floors to one`() {
        val h = host()
        adjust(h, 2, 7)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.advisedCount)
        assertEquals(3, h.state.spacing)
        assertEquals(1, h.state.remainder)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        adjust(h, 4, 120)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        adjust(h, 4, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(4, snap["clusterTotal"])
        assertEquals(120, snap["widthTotal"])
        assertEquals(30, snap["spacingTotal"])
    }

    @Test
    fun `reduce and empty counters accumulate across adjusts`() {
        val h = host()
        adjust(h, 20, 120)
        adjust(h, 0, 120)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.emptyCount)
        // 生产 Stats 无独立就绪桶；分支互斥穷尽，就绪条目数 = 事件总数 − 空态 − 需减串 − 非法。
        assertEquals(0, h.stats.eventTotal - h.stats.emptyCount - h.stats.reduceCount - h.stats.invalidCount)
    }

    @Test
    fun `failed adjust keeps previous valid resolution`() {
        val h = host()
        adjust(h, 4, 120)
        adjust(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.clusterCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        adjust(h, 4, 120)
        adjust(h, 20, 120)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
