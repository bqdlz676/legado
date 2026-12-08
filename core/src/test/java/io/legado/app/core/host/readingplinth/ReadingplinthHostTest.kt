package io.legado.app.core.host.readingplinth

import io.legado.app.core.host.readingplinth.ReadingplinthEvent
import io.legado.app.core.host.readingplinth.ReadingplinthHost
import io.legado.app.core.host.readingplinth.ReadingplinthMark
import io.legado.app.core.host.readingplinth.ReadingplinthStage
import io.legado.app.core.host.readingplinth.ReadingplinthStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读台座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingplinthHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingplinthHost()
        assertEquals(ReadingplinthStage.Empty, h.stage)
        assertEquals(0f, h.state.centerShift, 1e-4f)
        assertFalse(h.state.needWeight)
    }

    @Test
    fun `set tilt yields ready and center shift zero point four`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        assertEquals(ReadingplinthStage.Ready, h.stage)
        assertEquals(0.4f, h.state.centerShift, 1e-4f)
        assertFalse(h.state.needWeight)
    }

    @Test
    fun `center shift caps at one point six`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(60f))
        h.dispatch(ReadingplinthEvent.SetThick(80f))
        assertEquals(1.6f, h.state.centerShift, 1e-4f)
    }

    @Test
    fun `tilt below min and above max are clamped and degraded`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(-5f))
        assertEquals(0f, h.state.spec.tiltDeg, 1e-4f)
        h.dispatch(ReadingplinthEvent.SetTilt(70f))
        assertEquals(60f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingplinthStage.Degraded, h.stage)
    }

    @Test
    fun `thick below min and above max are clamped and degraded`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        h.dispatch(ReadingplinthEvent.SetThick(1f))
        assertEquals(3f, h.state.spec.bookThickMm, 1e-4f)
        h.dispatch(ReadingplinthEvent.SetThick(100f))
        assertEquals(80f, h.state.spec.bookThickMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingplinthStage.Degraded, h.stage)
    }

    @Test
    fun `deep tilted thick book needs weight and degrades`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(60f))
        h.dispatch(ReadingplinthEvent.SetThick(80f))
        assertTrue(h.state.needWeight)
        assertEquals(1, h.stats.needWeightCount)
        assertEquals(ReadingplinthMark.NEED_WEIGHT, h.lastMark)
        assertEquals(ReadingplinthStage.Degraded, h.stage)
    }

    @Test
    fun `need weight boundary excludes exactly one point zero shift`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(60f))
        h.dispatch(ReadingplinthEvent.SetThick(50f))
        assertEquals(1.0f, h.state.centerShift, 1e-4f)
        assertFalse(h.state.needWeight)
    }

    @Test
    fun `repeated identical tilt is idempotent`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingplinthMark.IDEMPOTENT, h.lastMark)
        // 倾斜、板厚两条合规事件各计一次成功；第三次幂等早退不增 success，故 successCount=2。
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical thick is idempotent`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingplinthMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting thick before tilt stays empty`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        assertEquals(ReadingplinthStage.Empty, h.stage)
        assertEquals(40f, h.state.spec.bookThickMm, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        h.dispatch(ReadingplinthEvent.Reset)
        assertEquals(ReadingplinthStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite tilt enters failed and later events are rejected`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(Float.NEGATIVE_INFINITY))
        assertEquals(ReadingplinthStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingplinthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite thick enters failed`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetThick(Float.NaN))
        assertEquals(ReadingplinthStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(70f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingplinthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设倾角 + 设书厚两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(30f))
        h.dispatch(ReadingplinthEvent.SetThick(40f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅倾角 60、书厚未设取 0，偏移 = (0/80)×(60/60)×1.6 = 0，不触发配重。
    @Test
    fun `tilt only blends zero thick part`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(60f))
        assertEquals(0f, h.state.centerShift, 1e-4f)
        assertFalse(h.state.needWeight)
    }

    @Test
    fun `repeated tilt event does not re-count need weight`() {
        val h = ReadingplinthHost()
        h.dispatch(ReadingplinthEvent.SetTilt(60f))
        h.dispatch(ReadingplinthEvent.SetThick(80f))
        assertTrue(h.state.needWeight)
        assertEquals(1, h.stats.needWeightCount)
        h.dispatch(ReadingplinthEvent.SetTilt(55f))
        assertTrue(h.state.needWeight)
        assertEquals(1, h.stats.needWeightCount)
    }
}
