package io.legado.app.core.host.butterwing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蝶翼对称性测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ButterwingHostTest {

    private fun host() = ButterwingHost()

    private fun measure(h: ButterwingHost, left: Int, right: Int, nowMs: Long = 0L) {
        h.dispatch(WingEvent.Measure(leftWidth = left, rightWidth = right, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero widths`() {
        val h = host()
        assertEquals(0, h.state.widthDiff)
        assertEquals(0, h.state.totalWidth)
        assertFalse(h.state.needMirrorFix)
        assertFalse(h.state.advisedMirror)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `equal wings leave ready symmetric result`() {
        val h = host()
        measure(h, 100, 100)
        assertEquals(0, h.state.widthDiff)
        assertEquals(200, h.state.totalWidth)
        assertFalse(h.state.needMirrorFix)
        assertFalse(h.state.advisedMirror)
        assertEquals(WingMark.READY, h.lastMark)
        assertEquals(WingStage.Ready, h.stage)
    }

    @Test
    fun `diff one stays within tolerance ready`() {
        val h = host()
        measure(h, 100, 101)
        assertEquals(1, h.state.widthDiff)
        assertEquals(201, h.state.totalWidth)
        assertFalse(h.state.needMirrorFix)
        assertEquals(WingStage.Ready, h.stage)
    }

    @Test
    fun `diff two triggers mirror fix degraded`() {
        val h = host()
        measure(h, 100, 102)
        assertEquals(2, h.state.widthDiff)
        assertEquals(202, h.state.totalWidth)
        assertTrue(h.state.needMirrorFix)
        assertTrue(h.state.advisedMirror)
        assertEquals(WingMark.MIRROR, h.lastMark)
        assertEquals("butterwing-mirror-fix", h.lastHint)
        assertEquals(WingStage.Degraded, h.stage)
    }

    @Test
    fun `asymmetric widths compute diff and total`() {
        val h = host()
        measure(h, 30, 45)
        assertEquals(15, h.state.widthDiff)
        assertEquals(75, h.state.totalWidth)
        assertTrue(h.state.needMirrorFix)
    }

    @Test
    fun `left smaller still takes absolute diff`() {
        val h = host()
        measure(h, 45, 30)
        assertEquals(15, h.state.widthDiff)
        assertEquals(75, h.state.totalWidth)
    }

    @Test
    fun `negative left width fails`() {
        val h = host()
        measure(h, -1, 10)
        assertEquals(WingMark.INVALID, h.lastMark)
        assertEquals("butterwing-invalid-input", h.lastHint)
        assertEquals(WingStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative right width fails`() {
        val h = host()
        measure(h, 10, -2)
        assertEquals(WingStage.Failed, h.stage)
        assertEquals(WingMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `both zero lands empty with wing mark`() {
        val h = host()
        measure(h, 0, 0)
        assertEquals(0, h.state.widthDiff)
        assertEquals(0, h.state.totalWidth)
        assertEquals(WingMark.WING_ZERO, h.lastMark)
        assertEquals("butterwing-wing-zero", h.lastHint)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `single side zero still measures mirror fix`() {
        val h = host()
        measure(h, 0, 10)
        assertEquals(10, h.state.widthDiff)
        assertEquals(10, h.state.totalWidth)
        assertTrue(h.state.needMirrorFix)
        assertEquals(WingStage.Degraded, h.stage)
    }

    @Test
    fun `mirror counters accumulate across measures`() {
        val h = host()
        measure(h, 100, 102)
        measure(h, 50, 50)
        assertEquals(1, h.stats.mirrorFixCount)
        assertEquals(302, h.stats.widthTotal)
        assertEquals(2, h.stats.diffTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 100, 100)
        h.dispatch(WingEvent.Reset)
        assertEquals(0, h.state.widthDiff)
        assertEquals(0, h.state.totalWidth)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(WingMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 100, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(200, snap["widthTotal"])
        assertEquals(0, snap["diffTotal"])
        assertEquals(0, snap["mirrorFixCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 100, 100)
        measure(h, -3, 1)
        assertEquals(0, h.state.widthDiff)
        assertEquals(200, h.state.totalWidth)
        assertEquals(100, h.state.leftWidth)
        assertEquals(WingStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 120, 60)
        assertEquals(120, h.state.leftWidth)
        assertEquals(60, h.state.rightWidth)
        assertEquals(60, h.state.widthDiff)
        assertEquals(180, h.state.totalWidth)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 100, 100)
        measure(h, 50, 52)
        h.dispatch(WingEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
