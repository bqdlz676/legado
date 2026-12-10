package io.legado.app.core.host.shelfsocle

import io.legado.app.core.host.shelfsocle.ShelfsocleEvent
import io.legado.app.core.host.shelfsocle.ShelfsocleHost
import io.legado.app.core.host.shelfsocle.ShelfsocleMark
import io.legado.app.core.host.shelfsocle.ShelfsocleStage
import io.legado.app.core.host.shelfsocle.ShelfsocleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架底座线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsocleHostTest {

    @Test
    fun `fresh host starts empty with zero presence and no hazard`() {
        val h = ShelfsocleHost()
        assertEquals(ShelfsocleStage.Empty, h.stage)
        assertEquals(0f, h.state.presence, 1e-4f)
        assertFalse(h.state.tripHazard)
    }

    @Test
    fun `full height and forty projection stay stable without hazard`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(180f))
        h.dispatch(ShelfsocleEvent.SetProjection(40f))
        // 180/180×0.7 = 0.7；40/60×0.3 = 0.2，合计 0.9；40 不大于 40，不绊脚。
        assertEquals(0.9f, h.state.presence, 1e-3f)
        assertFalse(h.state.tripHazard)
        assertEquals(ShelfsocleStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `mid height and projection yield half presence`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(30f))
        // 90/180×0.7 = 0.35；30/60×0.3 = 0.15，合计 0.5。
        assertEquals(0.5f, h.state.presence, 1e-3f)
        assertFalse(h.state.tripHazard)
    }

    @Test
    fun `projection above forty marks trip hazard and degrades`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(180f))
        h.dispatch(ShelfsocleEvent.SetProjection(45f))
        // 45/60×0.3 = 0.225，合计 0.925；45 > 40 判绊脚。
        assertEquals(0.925f, h.state.presence, 1e-3f)
        assertTrue(h.state.tripHazard)
        assertEquals(1, h.stats.tripHazardCount)
        assertEquals(ShelfsocleMark.TRIPHAZARD, h.lastMark)
        assertEquals(ShelfsocleStage.Degraded, h.stage)
    }

    @Test
    fun `projection exactly forty does not trip`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(180f))
        h.dispatch(ShelfsocleEvent.SetProjection(40f))
        assertFalse(h.state.tripHazard)
        assertEquals(0, h.stats.tripHazardCount)
    }

    @Test
    fun `height below zero clamps to zero and counts clamped`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(-5f))
        assertEquals(0f, h.state.spec.mouldingHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsocleMark.CLAMPED, h.lastMark)
        assertEquals(ShelfsocleStage.Degraded, h.stage)
    }

    @Test
    fun `height above hundred eighty clamps to hundred eighty`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(200f))
        assertEquals(180f, h.state.spec.mouldingHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection below zero clamps to zero`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(-3f))
        assertEquals(0f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsocleMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `projection above sixty clamps to sixty`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(70f))
        assertEquals(60f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same height and projection is idempotent`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(30f))
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(30f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfsocleMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.presence, 1e-3f)
    }

    @Test
    fun `projection before height is rejected and stays empty`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetProjection(30f))
        assertEquals(ShelfsocleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsocleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetHeight(Float.NaN))
        assertEquals(ShelfsocleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsocleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite projection enters failed`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(Float.POSITIVE_INFINITY))
        assertEquals(ShelfsocleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(180f))
        h.dispatch(ShelfsocleEvent.SetProjection(40f))
        h.dispatch(ShelfsocleEvent.Reset)
        assertEquals(ShelfsocleStage.Empty, h.stage)
        assertEquals(0f, h.state.presence, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(-5f))
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        assertEquals(ShelfsocleStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(-5f))
        h.dispatch(ShelfsocleEvent.SetProjection(30f))
        h.dispatch(ShelfsocleEvent.SetProjection(30f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfsocleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：线脚高等于下限 0mm 不钳制，回读高度，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(0f))
        assertEquals(0f, h.state.spec.mouldingHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：凸出量等于上限 60mm 不钳制，回读凸出量，不计 clamped（绊脚标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `projection equal upper bound clamps neither`() {
        val h = ShelfsocleHost()
        h.dispatch(ShelfsocleEvent.SetHeight(90f))
        h.dispatch(ShelfsocleEvent.SetProjection(60f))
        assertEquals(60f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
