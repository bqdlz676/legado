package io.legado.app.core.host.sealstamp

import io.legado.app.core.host.sealstamp.SealStampHost
import io.legado.app.core.host.sealstamp.SealStampStats
import io.legado.app.core.host.sealstamp.StampEvent
import io.legado.app.core.host.sealstamp.StampMark
import io.legado.app.core.host.sealstamp.StampStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落章进度纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SealStampHostTest {

    private fun host() = SealStampHost()

    private fun stamp(h: SealStampHost, progress: Int, nowMs: Long = 1700000000000L) {
        h.dispatch(StampEvent.Stamp(progress = progress, nowMs = nowMs))
    }

    @Test
    fun `fresh host starts empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.areaRatio)
        assertEquals(0, h.state.inkDensity)
        assertEquals(0, h.state.pressedArea)
        assertFalse(h.state.completed)
        assertEquals(StampStage.Empty, h.stage)
        assertEquals(StampMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero progress yields zero area with baseline density`() {
        val h = host()
        stamp(h, 0)
        assertEquals(0, h.state.areaRatio)
        assertEquals(600, h.state.inkDensity)
        assertEquals(0, h.state.pressedArea)
        assertFalse(h.state.completed)
        assertEquals(StampStage.Ready, h.stage)
    }

    @Test
    fun `half progress gives quarter area ratio and partial density`() {
        val h = host()
        stamp(h, 500)
        assertEquals(250, h.state.areaRatio)
        assertEquals(750, h.state.inkDensity)
        assertEquals(576, h.state.pressedArea)
        assertFalse(h.state.completed)
    }

    @Test
    fun `full progress completes stamp with full area`() {
        val h = host()
        stamp(h, 1000)
        assertEquals(1000, h.state.areaRatio)
        assertEquals(900, h.state.inkDensity)
        assertEquals(2304, h.state.pressedArea)
        assertTrue(h.state.completed)
        assertEquals(StampMark.COMPLETED, h.lastMark)
        assertEquals(1, h.stats.completedCount)
    }

    @Test
    fun `negative progress fails and counts invalid`() {
        val h = host()
        stamp(h, -1)
        assertEquals(StampStage.Failed, h.stage)
        assertEquals(StampMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `progress above thousand fails`() {
        val h = host()
        stamp(h, 1001)
        assertEquals(StampStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `small side clamps to minimum and degrades`() {
        val h = host()
        h.dispatch(StampEvent.Spec(side = 4, inkWet = 600, nowMs = 1700000000000L))
        stamp(h, 1000)
        assertEquals(256, h.state.pressedArea)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(StampMark.CLAMPED, h.lastMark)
        assertEquals(StampStage.Degraded, h.stage)
    }

    @Test
    fun `large side clamps to maximum`() {
        val h = host()
        h.dispatch(StampEvent.Spec(side = 200, inkWet = 600, nowMs = 1700000000000L))
        stamp(h, 1000)
        assertEquals(9216, h.state.pressedArea)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative side fails`() {
        val h = host()
        h.dispatch(StampEvent.Spec(side = -8, inkWet = 600, nowMs = 1700000000000L))
        assertEquals(StampStage.Failed, h.stage)
        assertEquals(StampMark.INVALID, h.lastMark)
    }

    @Test
    fun `oversized ink wet clamps to max`() {
        val h = host()
        h.dispatch(StampEvent.Spec(side = 48, inkWet = 1500, nowMs = 1700000000000L))
        stamp(h, 0)
        assertEquals(1000, h.state.inkDensity)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(StampStage.Degraded, h.stage)
    }

    @Test
    fun `saturated density caps at thousand and marks saturated`() {
        val h = host()
        h.dispatch(StampEvent.Spec(side = 48, inkWet = 1000, nowMs = 1700000000000L))
        stamp(h, 1000)
        assertEquals(1000, h.state.inkDensity)
        assertEquals(1, h.stats.saturatedCount)
        assertEquals(StampMark.SATURATED, h.lastMark)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        stamp(h, 800)
        h.dispatch(StampEvent.Reset)
        assertEquals(0, h.state.areaRatio)
        assertEquals(0, h.state.inkDensity)
        assertEquals(0, h.state.pressedArea)
        assertFalse(h.state.completed)
        assertEquals(StampStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        stamp(h, 500)
        stamp(h, 1000)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["completedCount"])
        assertEquals(2, snap["successCount"])
        val emptySnap = SealStampStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event timestamp anchor is carried without system clock`() {
        val h = host()
        stamp(h, 300, nowMs = 1700111222333L)
        assertEquals(1700111222333L, h.lastEventMs)
    }

    @Test
    fun `events after failed are rejected and counted`() {
        val h = host()
        stamp(h, -5)
        stamp(h, 500)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(StampMark.REJECTED, h.lastMark)
    }

    @Test
    fun `all reported values stay inside integer bounds`() {
        val h = host()
        stamp(h, 1000)
        assertTrue(h.state.areaRatio in 0..1000)
        assertTrue(h.state.inkDensity in 0..1000)
        assertTrue(h.state.pressedArea >= 0)
    }

    @Test
    fun `remaining completed on spec event does not increment count again`() {
        val h = host()
        stamp(h, 1000)
        assertEquals(1, h.stats.completedCount)
        h.dispatch(StampEvent.Spec(side = 48, inkWet = 600, nowMs = 1700000000000L))
        assertEquals(1, h.stats.completedCount)
        assertTrue(h.state.completed)
    }
}
