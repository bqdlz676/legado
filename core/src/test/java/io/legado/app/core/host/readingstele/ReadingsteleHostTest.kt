package io.legado.app.core.host.readingstele

import io.legado.app.core.host.readingstele.ReadingsteleEvent
import io.legado.app.core.host.readingstele.ReadingsteleHost
import io.legado.app.core.host.readingstele.ReadingsteleMark
import io.legado.app.core.host.readingstele.ReadingsteleStage
import io.legado.app.core.host.readingstele.ReadingsteleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读碑座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingsteleHostTest {

    @Test
    fun `fresh host starts empty with zero stability and no cradle`() {
        val h = ReadingsteleHost()
        assertEquals(ReadingsteleStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 1e-4f)
        assertFalse(h.state.needCradle)
        assertEquals(300f, h.state.spec.steleHeightMm, 1e-4f)
        assertEquals(0f, h.state.spec.tiltDeg, 1e-4f)
    }

    @Test
    fun `set height seeds condition and lands ready`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(1000f))
        assertEquals(ReadingsteleStage.Ready, h.stage)
        assertEquals(1000f, h.state.spec.steleHeightMm, 1e-4f)
        assertEquals(1f, h.state.stability, 1e-4f)
    }

    @Test
    fun `height below three hundred clamps and counts clamped`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(100f))
        assertEquals(300f, h.state.spec.steleHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingsteleStage.Degraded, h.stage)
        assertEquals(ReadingsteleMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height above two thousand clamps to two thousand`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(3000f))
        assertEquals(2000f, h.state.spec.steleHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt below zero clamps to zero and counts clamped`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(1000f))
        h.dispatch(ReadingsteleEvent.SetTilt(-9f))
        assertEquals(0f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt above forty five clamps to forty five`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(1000f))
        h.dispatch(ReadingsteleEvent.SetTilt(60f))
        assertEquals(45f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt before height known is rejected and stays empty`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetTilt(15f))
        assertEquals(ReadingsteleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingsteleMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.tiltDeg, 1e-4f)
    }

    @Test
    fun `tall and steep stele loses stability and needs cradle`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(2000f))
        h.dispatch(ReadingsteleEvent.SetTilt(45f))
        assertEquals(0f, h.state.stability, 1e-4f)
        assertTrue(h.state.needCradle)
        assertEquals(1, h.stats.needCradleCount)
        assertEquals(ReadingsteleMark.NEED_CRADLE, h.lastMark)
        assertEquals(ReadingsteleStage.Degraded, h.stage)
    }

    @Test
    fun `stability at exactly forty percent does not need cradle`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(2000f))
        h.dispatch(ReadingsteleEvent.SetTilt(27f))
        assertEquals(0.4f, h.state.stability, 1e-4f)
        assertFalse(h.state.needCradle)
        assertEquals(0, h.stats.needCradleCount)
    }

    @Test
    fun `stability below forty percent needs cradle`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(2000f))
        h.dispatch(ReadingsteleEvent.SetTilt(36f))
        assertEquals(0.2f, h.state.stability, 1e-4f)
        assertTrue(h.state.needCradle)
    }

    @Test
    fun `repeating same height and tilt is idempotent and keeps state`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(1000f))
        h.dispatch(ReadingsteleEvent.SetTilt(15f))
        h.dispatch(ReadingsteleEvent.SetHeight(1000f))
        h.dispatch(ReadingsteleEvent.SetTilt(15f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingsteleMark.IDEMPOTENT, h.lastMark)
        assertEquals(15f, h.state.spec.tiltDeg, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(100f))
        h.dispatch(ReadingsteleEvent.SetHeight(100f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ReadingsteleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingsteleEvent.SetTilt(15f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingsteleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(100f))
        h.dispatch(ReadingsteleEvent.SetTilt(60f))
        h.dispatch(ReadingsteleEvent.Reset)
        assertEquals(ReadingsteleStage.Empty, h.stage)
        assertFalse(h.state.needCradle)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(100f))
        h.dispatch(ReadingsteleEvent.SetHeight(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingsteleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `flat tilt keeps full stability`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(1000f))
        h.dispatch(ReadingsteleEvent.SetTilt(0f))
        assertEquals(1f, h.state.stability, 1e-4f)
        assertFalse(h.state.needCradle)
    }

    @Test
    fun `repeated height event does not re-count cradle`() {
        val h = ReadingsteleHost()
        h.dispatch(ReadingsteleEvent.SetHeight(2000f))
        h.dispatch(ReadingsteleEvent.SetTilt(45f))
        assertTrue(h.state.needCradle)
        assertEquals(1, h.stats.needCradleCount)
        h.dispatch(ReadingsteleEvent.SetHeight(1500f))
        assertTrue(h.state.needCradle)
        assertEquals(1, h.stats.needCradleCount)
    }
}
