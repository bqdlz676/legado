package io.legado.app.core.host.camelliaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 山茶纹花形纯 JVM 单测：正常 / 边界（0、极大、越界角）/ 非法入参 / 幂等 / 空态 / 弱对称六类齐，
 * 断言均为具体值——改坏行为即变红。
 */
class CamelliaformHostTest {

    private fun host() = CamelliaformHost()

    private fun sample(spacing: Int, angle: Int, curvature: Int) = PetalSample(spacing, angle, curvature)

    private fun inspect(h: CamelliaformHost, vararg samples: PetalSample, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(samples = samples.toList(), nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.EMPTY_SAMPLES, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `six balanced petals resolve symmetric ready`() {
        val h = host()
        inspect(
            h,
            sample(30, 0, 1),
            sample(30, 60, -1),
            sample(30, 120, 1),
            sample(30, 180, -1),
            sample(30, 240, 1),
            sample(30, 300, -1),
        )
        assertTrue(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(6, h.state.petalEstimate)
        assertEquals(6, h.state.symmetryAxis)
        assertEquals(25, h.state.widthRatio)
        assertEquals(30, h.state.avgSpacing)
        assertEquals(0, h.state.avgCurvature)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(-1, h.state.badIndex)
    }

    @Test
    fun `two petals symmetric`() {
        val h = host()
        inspect(h, sample(60, 0, 1), sample(60, 180, -1))
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.petalEstimate)
        assertEquals(2, h.state.symmetryAxis)
        assertEquals(50, h.state.widthRatio)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `three petals balanced`() {
        val h = host()
        inspect(h, sample(40, 0, 1), sample(40, 120, 0), sample(40, 240, -1))
        assertEquals(3, h.state.petalEstimate)
        assertEquals(3, h.state.symmetryAxis)
        assertTrue(h.state.resolved)
    }

    @Test
    fun `single petal degraded`() {
        val h = host()
        inspect(h, sample(20, 10, 5))
        assertFalse(h.state.resolved)
        assertEquals(FormReason.SINGLE_PETAL, h.state.reason)
        assertEquals(1, h.state.petalEstimate)
        assertEquals(1, h.state.symmetryAxis)
        assertEquals(16, h.state.widthRatio)
        assertEquals(FormMark.SINGLE_PETAL, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(1, h.stats.singleCount)
    }

    @Test
    fun `empty samples reports empty`() {
        val h = host()
        inspect(h)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.EMPTY_SAMPLES, h.state.reason)
        assertEquals("camelliaform-empty-samples", h.state.messageKey)
        assertEquals(0, h.state.sampleCount)
        assertEquals(FormMark.EMPTY_SAMPLES, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative spacing fails`() {
        val h = host()
        inspect(h, sample(-1, 0, 0))
        assertFalse(h.state.resolved)
        assertEquals(FormReason.SPACING_INVALID, h.state.reason)
        assertEquals(FormMark.SPACING_INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.state.errorCode)
        assertEquals(0, h.state.badIndex)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `angle 360 fails`() {
        val h = host()
        inspect(h, sample(10, 360, 0))
        assertEquals(FormReason.ANGLE_INVALID, h.state.reason)
        assertEquals(FormMark.ANGLE_INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(2, h.state.errorCode)
        assertEquals(0, h.state.badIndex)
    }

    @Test
    fun `negative angle fails and bad index points to second sample`() {
        val h = host()
        inspect(h, sample(10, 30, 0), sample(10, -5, 0))
        assertEquals(FormReason.ANGLE_INVALID, h.state.reason)
        assertEquals(2, h.state.errorCode)
        assertEquals(1, h.state.badIndex)
    }

    @Test
    fun `curvature over max fails`() {
        val h = host()
        inspect(h, sample(10, 30, 1001))
        assertEquals(FormReason.CURVATURE_INVALID, h.state.reason)
        assertEquals(FormMark.CURVATURE_INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(3, h.state.errorCode)
        assertEquals(0, h.state.badIndex)
    }

    @Test
    fun `angle zero and 359 accepted`() {
        val h = host()
        inspect(h, sample(30, 0, 1), sample(30, 359, -1))
        assertEquals(2, h.state.petalEstimate)
        assertEquals(2, h.state.symmetryAxis)
        assertTrue(h.state.resolved)
    }

    @Test
    fun `large spacing clamps ratio to one hundred`() {
        val h = host()
        inspect(h, sample(300, 0, 1), sample(300, 180, -1))
        assertEquals(100, h.state.widthRatio)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `idempotent repeated inspect keeps same conclusion`() {
        val h = host()
        val first = listOf(sample(30, 0, 1), sample(30, 180, -1))
        h.dispatch(FormEvent.Inspect(first, 0L))
        val snapshot = h.state
        h.dispatch(FormEvent.Inspect(first, 0L))
        assertEquals(snapshot.petalEstimate, h.state.petalEstimate)
        assertEquals(snapshot.symmetryAxis, h.state.symmetryAxis)
        assertEquals(snapshot.widthRatio, h.state.widthRatio)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, sample(30, 0, 1), sample(30, 180, -1))
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready and invalid counts accumulate`() {
        val h = host()
        inspect(h, sample(30, 0, 1), sample(30, 180, -1))
        inspect(h, sample(30, 60, 1), sample(30, 240, -1))
        inspect(h, sample(-1, 0, 0))
        assertEquals(2, h.stats.readyCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `unbalanced curvature degrades axis to one`() {
        val h = host()
        inspect(
            h,
            sample(30, 0, 1),
            sample(30, 60, 1),
            sample(30, 120, 1),
            sample(30, 180, 1),
        )
        assertEquals(4, h.state.petalEstimate)
        assertEquals(1, h.state.symmetryAxis)
        assertFalse(h.state.resolved)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals("camelliaform-asymmetric", h.state.messageKey)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, sample(30, 0, 1), sample(30, 180, -1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["singleCount"])
        assertEquals(1, snap["symmetricCount"])
    }
}
