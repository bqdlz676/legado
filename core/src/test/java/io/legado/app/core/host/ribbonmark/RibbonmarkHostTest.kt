package io.legado.app.core.host.ribbonmark

import io.legado.app.core.host.ribbonmark.RibbonmarkEvent
import io.legado.app.core.host.ribbonmark.RibbonmarkHost
import io.legado.app.core.host.ribbonmark.RibbonmarkMark
import io.legado.app.core.host.ribbonmark.RibbonmarkStage
import io.legado.app.core.host.ribbonmark.RibbonmarkStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签丝带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonmarkHostTest {

    @Test
    fun `fresh host starts empty with zero geometry`() {
        val h = RibbonmarkHost()
        assertEquals(RibbonmarkStage.Empty, h.stage)
        assertEquals(0, h.state.rect.h)
        assertEquals(0, h.state.triangle.c.x)
    }

    @Test
    fun `arrive normal bookmark yields ready rectangle and fold triangle`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1000L))
        assertEquals(RibbonmarkStage.Ready, h.stage)
        assertEquals(0, h.state.rect.x)
        assertEquals(200, h.state.rect.y)
        assertEquals(12, h.state.rect.w)
        assertEquals(64, h.state.rect.h)
        assertEquals(0, h.state.triangle.a.x)
        assertEquals(248, h.state.triangle.a.y)
        assertEquals(12, h.state.triangle.b.x)
        assertEquals(248, h.state.triangle.b.y)
        assertEquals(12, h.state.triangle.c.x)
        assertEquals(264, h.state.triangle.c.y)
    }

    @Test
    fun `position below zero clamps to top and counts clamped`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = -30, pageH = 800, nowMs = 1000L))
        assertEquals(0, h.state.spec.posY)
        assertEquals(0, h.state.rect.y)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RibbonmarkMark.CLAMPED, h.lastMark)
        assertEquals(RibbonmarkStage.Degraded, h.stage)
    }

    @Test
    fun `position above page height clamps to bottom and counts clamped`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 900, pageH = 800, nowMs = 1000L))
        assertEquals(800, h.state.spec.posY)
        assertEquals(800, h.state.rect.y)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ribbon tail is clipped at page bottom`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 760, pageH = 800, nowMs = 1000L))
        assertEquals(40, h.state.rect.h)
        assertEquals(784, h.state.triangle.a.y)
        assertEquals(800, h.state.triangle.c.y)
    }

    @Test
    fun `tune sets width length and fold leg`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonmarkEvent.Tune(ribbonW = 20, ribbonLen = 100, fold = 24, nowMs = 1001L))
        assertEquals(20, h.state.spec.ribbonW)
        assertEquals(100, h.state.spec.ribbonLen)
        assertEquals(24, h.state.spec.fold)
        assertEquals(20, h.state.rect.w)
        assertEquals(276, h.state.triangle.a.y)
        assertEquals(300, h.state.triangle.c.y)
    }

    @Test
    fun `tune zero or negative dimensions fall back to minimum and count invalid`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonmarkEvent.Tune(ribbonW = -5, ribbonLen = 0, fold = -2, nowMs = 1001L))
        assertEquals(1, h.state.spec.ribbonW)
        assertEquals(1, h.state.spec.ribbonLen)
        assertEquals(1, h.state.spec.fold)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RibbonmarkMark.INVALID, h.lastMark)
        assertEquals(RibbonmarkStage.Degraded, h.stage)
    }

    @Test
    fun `tune oversized dimensions clamp to upper bound`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonmarkEvent.Tune(ribbonW = 99, ribbonLen = 500, fold = 60, nowMs = 1001L))
        assertEquals(48, h.state.spec.ribbonW)
        assertEquals(320, h.state.spec.ribbonLen)
        assertEquals(32, h.state.spec.fold)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RibbonmarkMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `repeated identical arrive is idempotent`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(RibbonmarkMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `tune before arrive is rejected`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Tune(ribbonW = 20, ribbonLen = 100, fold = 24, nowMs = 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonmarkMark.REJECTED, h.lastMark)
        assertEquals(RibbonmarkStage.Empty, h.stage)
    }

    @Test
    fun `non positive page height enters failed and later events are rejected`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 10, pageH = 0, nowMs = 1000L))
        assertEquals(RibbonmarkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonmarkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = 200, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonmarkEvent.Reset)
        assertEquals(RibbonmarkStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(0, h.state.rect.h)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbonmarkHost()
        h.dispatch(RibbonmarkEvent.Arrive(posY = -30, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonmarkEvent.Tune(ribbonW = -1, ribbonLen = 100, fold = 16, nowMs = 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2L, snap["eventTotal"])
        assertEquals(1L, snap["clampedCount"])
        assertEquals(1L, snap["invalidCount"])
        assertEquals(1001L, snap["lastStamp"])
        val emptySnap = RibbonmarkStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
