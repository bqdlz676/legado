package io.legado.app.core.host.wanloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 万字单元落笔纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WanloopHostTest {

    private fun host() = WanloopHost()

    private fun inspect(h: WanloopHost, side: Int, stroke: Int, nowMs: Long = 0L) {
        h.dispatch(LoopEvent.Inspect(side = side, stroke = stroke, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(LoopReason.READY, h.state.reason)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ample clearance resolves ready with stroke total`() {
        val h = host()
        inspect(h, 20, 4)
        assertTrue(h.state.resolved)
        assertEquals(12, h.state.clearance)
        assertEquals(72, h.state.strokeTotal)
        assertFalse(h.state.needReduce)
        assertEquals(LoopReason.READY, h.state.reason)
        assertEquals("wanloop-ready", h.state.messageKey)
        assertEquals("wanloop-advice-none", h.state.adviceKey)
        assertEquals(LoopMark.READY, h.lastMark)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `clearance exactly two stays ready`() {
        val h = host()
        inspect(h, 10, 4)
        assertEquals(2, h.state.clearance)
        assertEquals(32, h.state.strokeTotal)
        assertFalse(h.state.needReduce)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `clearance one degrades and asks to reduce stroke`() {
        val h = host()
        inspect(h, 9, 4)
        assertFalse(h.state.resolved)
        assertEquals(1, h.state.clearance)
        assertEquals(28, h.state.strokeTotal)
        assertTrue(h.state.needReduce)
        assertEquals(LoopReason.CLEARANCE_LOW, h.state.reason)
        assertEquals("wanloop-clearance-low", h.state.messageKey)
        assertEquals("wanloop-advice-reduce-stroke", h.state.adviceKey)
        assertEquals(LoopMark.CLEARANCE_LOW, h.lastMark)
        assertEquals(LoopStage.Degraded, h.stage)
    }

    @Test
    fun `thin stroke zero keeps ready`() {
        val h = host()
        inspect(h, 20, 0)
        assertEquals(20, h.state.clearance)
        assertEquals(80, h.state.strokeTotal)
        assertFalse(h.state.needReduce)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `side seven stroke three sits one below bound`() {
        val h = host()
        inspect(h, 7, 3)
        assertEquals(1, h.state.clearance)
        assertTrue(h.state.needReduce)
        assertEquals(LoopStage.Degraded, h.stage)
    }

    @Test
    fun `zero side reports empty key`() {
        val h = host()
        inspect(h, 0, 0)
        assertFalse(h.state.resolved)
        assertEquals(LoopReason.SIDE_ZERO, h.state.reason)
        assertEquals("wanloop-side-zero", h.state.messageKey)
        assertEquals("wanloop-advice-set-side", h.state.adviceKey)
        assertEquals(0, h.state.strokeTotal)
        assertEquals(0, h.state.clearance)
        assertEquals(LoopMark.SIDE_ZERO, h.lastMark)
        assertEquals(LoopStage.Empty, h.stage)
    }

    @Test
    fun `negative side fails with invalid code`() {
        val h = host()
        inspect(h, -1, 2)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals("wanloop-invalid-input", h.lastHint)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative stroke fails`() {
        val h = host()
        inspect(h, 10, -1)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stroke wider than side fails`() {
        val h = host()
        inspect(h, 5, 6)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `validation beats empty side when stroke negative`() {
        val h = host()
        inspect(h, 0, -1)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 20, 4)
        h.dispatch(LoopEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(LoopMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 20, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["reduceCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 9, 4)
        inspect(h, 0, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 20, 4)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(20, h.state.side)
        assertEquals(LoopStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes inputs and exact derived values`() {
        val h = host()
        inspect(h, 16, 5)
        assertEquals(16, h.state.side)
        assertEquals(5, h.state.stroke)
        assertEquals(6, h.state.clearance)
        assertEquals(54, h.state.strokeTotal)
        assertFalse(h.state.needReduce)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 20, 4)
        inspect(h, 9, 4)
        h.dispatch(LoopEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
