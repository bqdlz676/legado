package io.legado.app.core.host.readingpulpit

import io.legado.app.core.host.readingpulpit.ReadingpulpitEvent
import io.legado.app.core.host.readingpulpit.ReadingpulpitHost
import io.legado.app.core.host.readingpulpit.ReadingpulpitMark
import io.legado.app.core.host.readingpulpit.ReadingpulpitStage
import io.legado.app.core.host.readingpulpit.ReadingpulpitStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 讲经台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpulpitHostTest {

    @Test
    fun `fresh host starts empty with zero comfort and no wrist press`() {
        val h = ReadingpulpitHost()
        assertEquals(ReadingpulpitStage.Empty, h.stage)
        assertEquals(0f, h.state.recitalComfort, 1e-4f)
        assertFalse(h.state.wristPressed)
    }

    @Test
    fun `set tilt seeds condition and leaves host non empty`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        assertTrue(h.stage != ReadingpulpitStage.Empty)
        assertEquals(15f, h.state.spec.topTiltDeg, 1e-4f)
    }

    @Test
    fun `compliant spec reaches ready stage`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        assertEquals(ReadingpulpitStage.Ready, h.stage)
        assertFalse(h.state.wristPressed)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `comfort blends tilt and rail parts`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        // (1 − 0)×0.5 + 900/1200×0.5 = 0.5 + 0.375 = 0.875。
        assertEquals(0.875f, h.state.recitalComfort, 1e-3f)
    }

    @Test
    fun `tilt below minimum clamps to zero and counts clamped`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(-5f))
        assertEquals(0f, h.state.spec.topTiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpulpitMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpulpitStage.Degraded, h.stage)
    }

    @Test
    fun `tilt above maximum clamps to forty five`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(60f))
        assertEquals(45f, h.state.spec.topTiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rail below minimum clamps to six hundred`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(500f))
        assertEquals(600f, h.state.spec.railHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpulpitMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `rail above maximum clamps to twelve hundred`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(1300f))
        assertEquals(1200f, h.state.spec.railHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rail below gate is flagged wrist pressed`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(700f))
        assertTrue(h.state.wristPressed)
        assertEquals(1, h.stats.wristPressedCount)
        assertEquals(ReadingpulpitMark.WRIST_PRESSED, h.lastMark)
        assertEquals(ReadingpulpitStage.Degraded, h.stage)
    }

    @Test
    fun `rail exactly seven fifty does not press wrist`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(750f))
        assertFalse(h.state.wristPressed)
        assertEquals(0, h.stats.wristPressedCount)
    }

    @Test
    fun `rail just below gate presses wrist`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(749f))
        assertTrue(h.state.wristPressed)
    }

    @Test
    fun `repeating same tilt and rail is idempotent`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpulpitMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `rail before tilt is rejected and stays empty`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        assertEquals(ReadingpulpitStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpulpitMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite tilt enters failed and later events are rejected`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(Float.NaN))
        assertEquals(ReadingpulpitStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpulpitMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite rail enters failed`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetRail(Float.POSITIVE_INFINITY))
        assertEquals(ReadingpulpitStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        h.dispatch(ReadingpulpitEvent.Reset)
        assertEquals(ReadingpulpitStage.Empty, h.stage)
        assertEquals(0f, h.state.recitalComfort, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(60f))
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        assertEquals(ReadingpulpitStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(60f))
        h.dispatch(ReadingpulpitEvent.SetRail(700f))
        h.dispatch(ReadingpulpitEvent.SetRail(700f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["wristPressedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpulpitStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设倾角 + 设扶手两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        h.dispatch(ReadingpulpitEvent.SetRail(900f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设理想倾角 15、扶手未设取 600，舒适 = (1−0)×0.5 + 600/1200×0.5 = 0.75；扶手未设前不判压腕。
    @Test
    fun `tilt only blends minimum rail part`() {
        val h = ReadingpulpitHost()
        h.dispatch(ReadingpulpitEvent.SetTilt(15f))
        assertEquals(0.75f, h.state.recitalComfort, 1e-4f)
        assertFalse(h.state.wristPressed)
    }
}
