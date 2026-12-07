package io.legado.app.core.host.wanjoin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 万字转角接续纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WanjoinHostTest {

    private fun host() = WanjoinHost()

    private fun inspect(h: WanjoinHost, prev: Int, angle: Int, side: Int, nowMs: Long = 0L) {
        h.dispatch(JoinEvent.Inspect(prevAngle = prev, angle = angle, side = side, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(JoinReason.READY, h.state.reason)
        assertEquals(JoinStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `same angle joins ready with snapped suggestion`() {
        val h = host()
        inspect(h, 90, 90, 20)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.diff)
        assertTrue(h.state.joined)
        assertFalse(h.state.staggered)
        assertEquals(90, h.state.suggestedAngle)
        assertEquals(JoinReason.READY, h.state.reason)
        assertEquals("wanjoin-ready", h.state.messageKey)
        assertEquals("wanjoin-advice-none", h.state.adviceKey)
        assertEquals(JoinMark.READY, h.lastMark)
        assertEquals(JoinStage.Ready, h.stage)
    }

    @Test
    fun `diff within tolerance two joins ready`() {
        val h = host()
        inspect(h, 90, 92, 20)
        assertEquals(2, h.state.diff)
        assertTrue(h.state.joined)
        assertFalse(h.state.staggered)
        assertEquals(92, h.state.angle)
        assertEquals(JoinStage.Ready, h.stage)
    }

    @Test
    fun `diff three degrades and suggests neighbor angle`() {
        val h = host()
        inspect(h, 90, 93, 20)
        assertFalse(h.state.resolved)
        assertEquals(3, h.state.diff)
        assertFalse(h.state.joined)
        assertTrue(h.state.staggered)
        assertEquals(90, h.state.suggestedAngle)
        assertEquals(JoinReason.STAGGERED, h.state.reason)
        assertEquals("wanjoin-staggered", h.state.messageKey)
        assertEquals("wanjoin-advice-align-neighbor", h.state.adviceKey)
        assertEquals(JoinMark.STAGGERED, h.lastMark)
        assertEquals(JoinStage.Degraded, h.stage)
    }

    @Test
    fun `wide angle gap flags stagger and aligns to zero`() {
        val h = host()
        inspect(h, 0, 180, 20)
        assertEquals(180, h.state.diff)
        assertTrue(h.state.staggered)
        assertEquals(0, h.state.suggestedAngle)
        assertEquals(JoinStage.Degraded, h.stage)
    }

    @Test
    fun `ready half cardinal snaps to ninety`() {
        val h = host()
        inspect(h, 45, 45, 20)
        assertEquals(90, h.state.suggestedAngle)
        assertEquals(JoinStage.Ready, h.stage)
    }

    @Test
    fun `three hundred snaps to two seventy`() {
        val h = host()
        inspect(h, 300, 300, 20)
        assertEquals(270, h.state.suggestedAngle)
        assertEquals(JoinStage.Ready, h.stage)
    }

    @Test
    fun `zero side reports empty key`() {
        val h = host()
        inspect(h, 90, 90, 0)
        assertFalse(h.state.resolved)
        assertEquals(JoinReason.SIDE_ZERO, h.state.reason)
        assertEquals("wanjoin-side-zero", h.state.messageKey)
        assertEquals("wanjoin-advice-set-side", h.state.adviceKey)
        assertFalse(h.state.joined)
        assertEquals(90, h.state.suggestedAngle)
        assertEquals(JoinMark.SIDE_ZERO, h.lastMark)
        assertEquals(JoinStage.Empty, h.stage)
    }

    @Test
    fun `angle three sixty fails with invalid code`() {
        val h = host()
        inspect(h, 90, 360, 20)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals("wanjoin-invalid-input", h.lastHint)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative angle fails`() {
        val h = host()
        inspect(h, 90, -1, 20)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative previous angle fails`() {
        val h = host()
        inspect(h, -5, 90, 20)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative side fails`() {
        val h = host()
        inspect(h, 90, 90, -1)
        assertEquals(JoinStage.Failed, h.stage)
        assertEquals(JoinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 90, 90, 20)
        h.dispatch(JoinEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(JoinStage.Empty, h.stage)
        assertEquals(JoinMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 90, 90, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["staggerCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 90, 93, 20)
        inspect(h, 90, 90, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.staggerCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 90, 90, 20)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(90, h.state.prevAngle)
        assertEquals(JoinStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes inputs and exact diff`() {
        val h = host()
        inspect(h, 180, 181, 16)
        assertEquals(180, h.state.prevAngle)
        assertEquals(181, h.state.angle)
        assertEquals(16, h.state.side)
        assertEquals(1, h.state.diff)
        assertTrue(h.state.joined)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 90, 90, 20)
        inspect(h, 90, 93, 20)
        h.dispatch(JoinEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
