package io.legado.app.core.host.shelfrail

import io.legado.app.core.host.shelfrail.ShelfrailEvent
import io.legado.app.core.host.shelfrail.ShelfrailHost
import io.legado.app.core.host.shelfrail.ShelfrailMark
import io.legado.app.core.host.shelfrail.ShelfrailStage
import io.legado.app.core.host.shelfrail.ShelfrailStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架挡条状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfrailHostTest {

    @Test
    fun `fresh host starts empty with zero anti fall`() {
        val h = ShelfrailHost()
        assertEquals(ShelfrailStage.Empty, h.stage)
        assertEquals(0f, h.state.antiFall, 0.0001f)
        assertFalse(h.state.blocksRetrieval)
    }

    @Test
    fun `moderate height and tilt land ready with computed anti fall`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        h.dispatch(ShelfrailEvent.SetTilt(20f))
        assertEquals(ShelfrailStage.Ready, h.stage)
        assertEquals(0.4833333f, h.state.antiFall, 0.0001f)
        assertFalse(h.state.blocksRetrieval)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `height above sixty clamps to max`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(90f))
        assertEquals(60f, h.state.spec.railHeightMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below ten clamps to min`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(-2f))
        assertEquals(10f, h.state.spec.railHeightMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt above forty five clamps to max`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        h.dispatch(ShelfrailEvent.SetTilt(60f))
        assertEquals(45f, h.state.spec.tiltDeg, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt below zero clamps to min`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        h.dispatch(ShelfrailEvent.SetTilt(-5f))
        assertEquals(0f, h.state.spec.tiltDeg, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `steep tilt marks blocks retrieval and degrades`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(60f))
        h.dispatch(ShelfrailEvent.SetTilt(45f))
        assertEquals(1f, h.state.antiFall, 0.0001f)
        assertTrue(h.state.blocksRetrieval)
        assertEquals(1, h.stats.blocksCount)
        assertEquals(ShelfrailStage.Degraded, h.stage)
    }

    @Test
    fun `height event keeps blocks without double count`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(60f))
        h.dispatch(ShelfrailEvent.SetTilt(45f))
        assertTrue(h.state.blocksRetrieval)
        h.dispatch(ShelfrailEvent.SetHeight(55f))
        assertTrue(h.state.blocksRetrieval)
        assertEquals(1, h.stats.blocksCount)
    }

    @Test
    fun `repeated height event is idempotent`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        h.dispatch(ShelfrailEvent.SetTilt(20f))
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfrailMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated tilt event is idempotent`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        h.dispatch(ShelfrailEvent.SetTilt(20f))
        val before = h.stats.successCount
        h.dispatch(ShelfrailEvent.SetTilt(20f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfrailMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        h.dispatch(ShelfrailEvent.SetTilt(20f))
        h.dispatch(ShelfrailEvent.Reset)
        assertEquals(ShelfrailStage.Empty, h.stage)
        // Reset 后按下限推导防倒率：10/60×0.7 + 0/45×0.3 = 7/60 ≈ 0.11667，非归零。
        assertEquals(0.11666667f, h.state.antiFall, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(90f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfrailStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set tilt before height is rejected`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetTilt(20f))
        assertEquals(ShelfrailStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfrailMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height lands failed and rejected`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(Float.NaN))
        assertEquals(ShelfrailStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ShelfrailEvent.SetHeight(30f))
        assertEquals(ShelfrailStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `shallow rail does not block retrieval`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(20f))
        h.dispatch(ShelfrailEvent.SetTilt(10f))
        assertEquals(0.3f, h.state.antiFall, 0.0001f)
        assertFalse(h.state.blocksRetrieval)
        assertEquals(0, h.stats.blocksCount)
    }

    // 主路径：挡条高等于下限 10mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(10f))
        assertEquals(10f, h.state.spec.railHeightMm, 0.0001f)
        assertEquals(ShelfrailMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：倾角等于上限 45° 不钳制，回读倾角，不计 clamped。
    @Test
    fun `tilt equal upper bound clamps neither`() {
        val h = ShelfrailHost()
        h.dispatch(ShelfrailEvent.SetHeight(60f))
        h.dispatch(ShelfrailEvent.SetTilt(45f))
        assertEquals(45f, h.state.spec.tiltDeg, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
    }
}
