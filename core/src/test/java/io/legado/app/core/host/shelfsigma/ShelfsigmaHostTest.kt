package io.legado.app.core.host.shelfsigma

import io.legado.app.core.host.shelfsigma.ShelfsigmaEvent
import io.legado.app.core.host.shelfsigma.ShelfsigmaHost
import io.legado.app.core.host.shelfsigma.ShelfsigmaMark
import io.legado.app.core.host.shelfsigma.ShelfsigmaStage
import io.legado.app.core.host.shelfsigma.ShelfsigmaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 半月形榻状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsigmaHostTest {

    @Test
    fun `fresh host starts empty with zero fit and not sagged`() {
        val h = ShelfsigmaHost()
        assertEquals(ShelfsigmaStage.Empty, h.stage)
        assertEquals(0f, h.state.fit, 1e-6f)
        assertFalse(h.state.sagged)
    }

    @Test
    fun `set length lands ready with configured length`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        assertEquals(ShelfsigmaStage.Ready, h.stage)
        assertEquals(1200f, h.state.spec.couchLengthMm, 1e-6f)
    }

    @Test
    fun `full range length and bulge computes full fit`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(2400f))
        h.dispatch(ShelfsigmaEvent.SetBulge(1f))
        assertEquals(1f, h.state.fit, 1e-6f)
        assertEquals(ShelfsigmaStage.Ready, h.stage)
    }

    @Test
    fun `mid values compute half fit`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.5f))
        assertEquals(0.5f, h.state.fit, 1e-6f)
    }

    @Test
    fun `length below six hundred clamps and counts clamped degraded`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(120f))
        assertEquals(600f, h.state.spec.couchLengthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsigmaStage.Degraded, h.stage)
        assertEquals(ShelfsigmaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `length above twenty four hundred clamps to twenty four hundred`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(9000f))
        assertEquals(2400f, h.state.spec.couchLengthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bulge below zero and above one both clamp`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        h.dispatch(ShelfsigmaEvent.SetBulge(-0.4f))
        assertEquals(0f, h.state.spec.arcBulge, 1e-6f)
        h.dispatch(ShelfsigmaEvent.SetBulge(1.5f))
        assertEquals(1f, h.state.spec.arcBulge, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low bulge marks sagged and counts`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.1f))
        assertTrue(h.state.sagged)
        assertEquals(1, h.stats.saggedCount)
        assertEquals(ShelfsigmaStage.Degraded, h.stage)
        assertEquals(ShelfsigmaMark.SAGGED, h.lastMark)
    }

    @Test
    fun `bulge at two tenth stays not sagged`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.2f))
        assertFalse(h.state.sagged)
        assertEquals(0, h.stats.saggedCount)
    }

    @Test
    fun `repeated same length is idempotent and state unchanged`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        val before = h.state.fit
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfsigmaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.fit, 1e-6f)
        assertEquals(1200f, h.state.spec.couchLengthMm, 1e-6f)
    }

    @Test
    fun `repeated same bulge is idempotent`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.7f))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.7f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.7f, h.state.spec.arcBulge, 1e-6f)
    }

    @Test
    fun `non finite length fails the host`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(Float.NaN))
        assertEquals(ShelfsigmaStage.Failed, h.stage)
        assertEquals(ShelfsigmaMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(Float.NaN))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.5f))
        assertEquals(ShelfsigmaStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsigmaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(120f))
        h.dispatch(ShelfsigmaEvent.SetBulge(0.05f))
        h.dispatch(ShelfsigmaEvent.Reset)
        assertEquals(ShelfsigmaStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.couchLengthMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(120f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfsigmaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：榻长等于下限 600mm 不钳制，回读榻长，不计 clamped。
    @Test
    fun `length equal lower bound clamps neither`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(600f))
        assertEquals(600f, h.state.spec.couchLengthMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：凸度等于上限 1 不钳制，回读凸度，不计 clamped。
    @Test
    fun `bulge equal upper bound clamps neither`() {
        val h = ShelfsigmaHost()
        h.dispatch(ShelfsigmaEvent.SetLength(1200f))
        h.dispatch(ShelfsigmaEvent.SetBulge(1f))
        assertEquals(1f, h.state.spec.arcBulge, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
