package io.legado.app.core.host.bambloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竹节纹排节纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BambloopHostTest {

    private fun host() = BambloopHost()

    private fun inspect(h: BambloopHost, total: Int, pitch: Int, nowMs: Long = 0L) {
        h.dispatch(LoopEvent.Inspect(totalHeight = total, pitch = pitch, nowMs = nowMs))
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
    fun `exact division resolves ready with full segments`() {
        val h = host()
        inspect(h, 100, 20)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.segmentCount)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needTrim)
        assertEquals(LoopReason.READY, h.state.reason)
        assertEquals("bambloop-ready", h.state.messageKey)
        assertEquals("bambloop-advice-none", h.state.adviceKey)
        assertEquals(LoopMark.READY, h.lastMark)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `short tail degrades and asks to trim`() {
        val h = host()
        inspect(h, 100, 30)
        assertFalse(h.state.resolved)
        assertEquals(3, h.state.segmentCount)
        assertEquals(10, h.state.remainder)
        assertTrue(h.state.needTrim)
        assertEquals(LoopReason.SHORT_TAIL, h.state.reason)
        assertEquals("bambloop-short-tail", h.state.messageKey)
        assertEquals("bambloop-advice-trim-tail", h.state.adviceKey)
        assertEquals(LoopMark.SHORT_TAIL, h.lastMark)
        assertEquals(LoopStage.Degraded, h.stage)
    }

    @Test
    fun `tail half or more is kept without trim`() {
        val h = host()
        inspect(h, 100, 40)
        assertEquals(2, h.state.segmentCount)
        assertEquals(20, h.state.remainder)
        assertFalse(h.state.needTrim)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `tail just under half still triggers trim`() {
        val h = host()
        inspect(h, 99, 40)
        assertEquals(2, h.state.segmentCount)
        assertEquals(19, h.state.remainder)
        assertTrue(h.state.needTrim)
        assertEquals(LoopStage.Degraded, h.stage)
    }

    @Test
    fun `zero height reports empty key`() {
        val h = host()
        inspect(h, 0, 20)
        assertFalse(h.state.resolved)
        assertEquals(LoopReason.HEIGHT_ZERO, h.state.reason)
        assertEquals("bambloop-height-zero", h.state.messageKey)
        assertEquals("bambloop-advice-set-height", h.state.adviceKey)
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.remainder)
        assertEquals(LoopMark.HEIGHT_ZERO, h.lastMark)
        assertEquals(LoopStage.Empty, h.stage)
    }

    @Test
    fun `zero pitch fails with invalid code`() {
        val h = host()
        inspect(h, 100, 0)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals("bambloop-invalid-input", h.lastHint)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative total height fails`() {
        val h = host()
        inspect(h, -1, 20)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative pitch fails`() {
        val h = host()
        inspect(h, 100, -1)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `validation beats zero height when pitch negative`() {
        val h = host()
        inspect(h, 0, -1)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 100, 20)
        h.dispatch(LoopEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(LoopMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 100, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["shortTailCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 100, 30)
        inspect(h, 0, 20)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.shortTailCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 100, 20)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.totalHeight)
        assertEquals(LoopStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes inputs and exact quotient remainder`() {
        val h = host()
        inspect(h, 120, 25)
        assertEquals(120, h.state.totalHeight)
        assertEquals(25, h.state.pitch)
        assertEquals(4, h.state.segmentCount)
        assertEquals(20, h.state.remainder)
        assertFalse(h.state.needTrim)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 100, 20)
        inspect(h, 0, 20)
        h.dispatch(LoopEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `snapshot keys tally ready degraded empty and invalid`() {
        val h = host()
        inspect(h, 100, 20)
        inspect(h, 100, 30)
        inspect(h, 0, 20)
        inspect(h, 100, 0)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["shortTailCount"])
        // 末条 inspect(100,0) pitch=0 落 invalid，reasonCode=CODE_INVALID_INPUT=1（Host:59-63/:154）。
        assertEquals(1, h.reasonCode)
    }
}
