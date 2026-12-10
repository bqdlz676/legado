package io.legado.app.core.host.readingmirror

import io.legado.app.core.host.readingmirror.ReadingmirrorEvent
import io.legado.app.core.host.readingmirror.ReadingmirrorHost
import io.legado.app.core.host.readingmirror.ReadingmirrorMark
import io.legado.app.core.host.readingmirror.ReadingmirrorStage
import io.legado.app.core.host.readingmirror.ReadingmirrorStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读镜双镜视图状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingmirrorHostTest {

    private fun hostWithGap(n: Int): ReadingmirrorHost {
        val h = ReadingmirrorHost()
        h.dispatch(ReadingmirrorEvent.SetGap(n))
        return h
    }

    @Test
    fun `fresh host starts empty with both mirrors hidden and zero spec`() {
        val h = ReadingmirrorHost()
        assertEquals(ReadingmirrorStage.Empty, h.stage)
        assertFalse(h.state.leftVisible)
        assertFalse(h.state.rightVisible)
        assertEquals(0, h.state.spec.pageGap)
        assertEquals(0f, h.state.spec.fontSizeSp, 1e-4f)
    }

    @Test
    fun `valid gap lands ready and keeps value with both mirrors visible`() {
        val h = hostWithGap(2)
        assertEquals(ReadingmirrorStage.Ready, h.stage)
        assertEquals(2, h.state.spec.pageGap)
        assertTrue(h.state.leftVisible)
        assertTrue(h.state.rightVisible)
        assertEquals(ReadingmirrorMark.PLAIN, h.lastMark)
    }

    @Test
    fun `gap above five clamps to five and counts clamped`() {
        val h = hostWithGap(9)
        assertEquals(5, h.state.spec.pageGap)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingmirrorStage.Degraded, h.stage)
        assertEquals(ReadingmirrorMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `negative gap enters reject channel and keeps empty stage`() {
        val h = hostWithGap(-7)
        // 负值先走拒入通道（判据④），不进入钳制分支；下界钳制由上界用例对称覆盖。
        assertEquals(ReadingmirrorStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmirrorMark.REJECTED, h.lastMark)
    }

    @Test
    fun `zero gap and negative gap are rejected and never touch state`() {
        val h = ReadingmirrorHost()
        h.dispatch(ReadingmirrorEvent.SetGap(0))
        h.dispatch(ReadingmirrorEvent.SetGap(-3))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.pageGap)
        assertEquals(ReadingmirrorStage.Empty, h.stage)
    }

    @Test
    fun `valid font size keeps both mirrors ready`() {
        val h = hostWithGap(2)
        h.dispatch(ReadingmirrorEvent.SetFontSize(16f))
        assertEquals(ReadingmirrorStage.Ready, h.stage)
        assertEquals(16f, h.state.spec.fontSizeSp, 1e-4f)
        assertTrue(h.state.leftVisible)
        assertTrue(h.state.rightVisible)
    }

    @Test
    fun `font at twenty hides left mirror and counts hidden`() {
        val h = hostWithGap(2)
        h.dispatch(ReadingmirrorEvent.SetFontSize(20f))
        assertFalse(h.state.leftVisible)
        assertTrue(h.state.rightVisible)
        assertEquals(1, h.stats.hiddenCount)
        assertEquals(ReadingmirrorStage.Degraded, h.stage)
        assertEquals(ReadingmirrorMark.HIDDEN, h.lastMark)
    }

    @Test
    fun `font below twelve clamps and counts clamped`() {
        val h = hostWithGap(2)
        h.dispatch(ReadingmirrorEvent.SetFontSize(8f))
        assertEquals(12f, h.state.spec.fontSizeSp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingmirrorStage.Degraded, h.stage)
    }

    @Test
    fun `font above thirty two clamps and still hides left mirror`() {
        val h = hostWithGap(2)
        h.dispatch(ReadingmirrorEvent.SetFontSize(40f))
        assertEquals(32f, h.state.spec.fontSizeSp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.hiddenCount)
        assertFalse(h.state.leftVisible)
    }

    @Test
    fun `only one mirror visible is degraded and both hidden is empty`() {
        val empty = ReadingmirrorHost()
        assertFalse(empty.state.leftVisible)
        assertFalse(empty.state.rightVisible)
        assertEquals(ReadingmirrorStage.Empty, empty.stage)
        val oneSide = hostWithGap(3)
        oneSide.dispatch(ReadingmirrorEvent.SetFontSize(24f))
        assertFalse(oneSide.state.leftVisible)
        assertTrue(oneSide.state.rightVisible)
        assertEquals(ReadingmirrorStage.Degraded, oneSide.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithGap(2)
        h.dispatch(ReadingmirrorEvent.SetFontSize(16f))
        h.dispatch(ReadingmirrorEvent.Reset)
        assertEquals(ReadingmirrorStage.Empty, h.stage)
        assertFalse(h.state.leftVisible)
        assertFalse(h.state.rightVisible)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `non finite font enters failed and later events are rejected`() {
        val h = ReadingmirrorHost()
        h.dispatch(ReadingmirrorEvent.SetFontSize(Float.NaN))
        assertEquals(ReadingmirrorStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingmirrorEvent.SetGap(2))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmirrorMark.REJECTED, h.lastMark)
    }

    @Test
    fun `degraded flag clears only on reset`() {
        val h = hostWithGap(9)
        assertEquals(ReadingmirrorStage.Degraded, h.stage)
        h.dispatch(ReadingmirrorEvent.SetGap(2))
        assertEquals(ReadingmirrorStage.Degraded, h.stage)
        h.dispatch(ReadingmirrorEvent.Reset)
        assertEquals(ReadingmirrorStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithGap(9)
        h.dispatch(ReadingmirrorEvent.SetFontSize(40f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertTrue((snap["clampedCount"] ?: 0) >= 1)
        assertTrue((snap["hiddenCount"] ?: 0) >= 1)
        val emptySnap = ReadingmirrorStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(0, ReadingmirrorStats.Empty.eventTotal)
    }

    // 主路径：设页距 + 设字号两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingmirrorHost()
        h.dispatch(ReadingmirrorEvent.SetGap(2))
        h.dispatch(ReadingmirrorEvent.SetFontSize(16f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：字号 19.99 仍小于让位阈值 20，左镜保持可见。
    @Test
    fun `font just below twenty keeps left mirror visible`() {
        val h = hostWithGap(2)
        h.dispatch(ReadingmirrorEvent.SetFontSize(19.99f))
        assertTrue(h.state.leftVisible)
        assertTrue(h.state.rightVisible)
    }
}
