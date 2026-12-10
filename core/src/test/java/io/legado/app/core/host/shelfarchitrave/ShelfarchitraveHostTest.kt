package io.legado.app.core.host.shelfarchitrave

import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveEvent
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveHost
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveMark
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveStage
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐枋状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfarchitraveHostTest {

    @Test
    fun `fresh host starts empty with zero stiffness and no sag`() {
        val h = ShelfarchitraveHost()
        assertEquals(ShelfarchitraveStage.Empty, h.stage)
        assertEquals(0f, h.state.stiffness, 1e-4f)
        assertFalse(h.state.sagging)
    }

    @Test
    fun `set beam seeds condition and lands ready`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        assertEquals(ShelfarchitraveStage.Ready, h.stage)
        assertEquals(600f, h.state.spec.beamHeightMm, 1e-4f)
    }

    @Test
    fun `tall beam on mid span computes eighty percent stiffness without sag`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(3300))
        // 600/600×0.6 + (6000-3300)/5400×0.4 = 0.6 + 0.2 = 0.8。
        assertEquals(0.8f, h.state.stiffness, 1e-4f)
        assertFalse(h.state.sagging)
        assertEquals(ShelfarchitraveStage.Ready, h.stage)
    }

    @Test
    fun `beam below eighty clamps to eighty and counts clamped`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(50f))
        assertEquals(80f, h.state.spec.beamHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfarchitraveMark.CLAMPED, h.lastMark)
        assertEquals(ShelfarchitraveStage.Degraded, h.stage)
    }

    @Test
    fun `beam above six hundred clamps to six hundred`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(900f))
        assertEquals(600f, h.state.spec.beamHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `span below six hundred clamps to six hundred`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(300f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(300))
        assertEquals(600, h.state.spec.spanMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfarchitraveMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `span above six thousand clamps to six thousand`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(300f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(9000))
        assertEquals(6000, h.state.spec.spanMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wide span beyond four thousand five hundred sags and counts sagging`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(5000))
        assertTrue(h.state.sagging)
        assertEquals(1, h.stats.saggingCount)
        assertEquals(ShelfarchitraveMark.SAGGING, h.lastMark)
        assertEquals(ShelfarchitraveStage.Degraded, h.stage)
    }

    @Test
    fun `span exactly four thousand five hundred does not sag but above does`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(4500))
        assertFalse(h.state.sagging)
        h.dispatch(ShelfarchitraveEvent.SetSpan(4501))
        assertTrue(h.state.sagging)
        assertEquals(1, h.stats.saggingCount)
    }

    @Test
    fun `short beam at full long span yields eight percent stiffness`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(80f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(6000))
        // 80/600×0.6 + 0 = 0.08。
        assertEquals(0.08f, h.state.stiffness, 1e-4f)
    }

    @Test
    fun `repeating same beam and span is idempotent`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(3300))
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(3300))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfarchitraveMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.8f, h.state.stiffness, 1e-4f)
    }

    @Test
    fun `span before beam is rejected and stays empty`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetSpan(3300))
        assertEquals(ShelfarchitraveStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarchitraveMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite beam enters failed and later events are rejected`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(Float.POSITIVE_INFINITY))
        assertEquals(ShelfarchitraveStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfarchitraveEvent.SetSpan(3300))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfarchitraveMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(3300))
        h.dispatch(ShelfarchitraveEvent.Reset)
        assertEquals(ShelfarchitraveStage.Empty, h.stage)
        assertEquals(0f, h.state.stiffness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(50f))
        h.dispatch(ShelfarchitraveEvent.SetBeam(50f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfarchitraveStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `stiffness clamps to full one on tallest shortest span`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(600))
        assertEquals(1f, h.state.stiffness, 1e-4f)
        assertFalse(h.state.sagging)
    }

    // 主路径：梁高等于下限 80mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `beam equal lower bound clamps neither`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(80f))
        assertEquals(80f, h.state.spec.beamHeightMm, 1e-4f)
        assertEquals(ShelfarchitraveMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：跨度等于下限 600mm 不钳制，不计 clamped。
    @Test
    fun `span equal lower bound clamps neither`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(300f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(600))
        assertEquals(600, h.state.spec.spanMm)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `second beam dispatch does not double count sagging`() {
        val h = ShelfarchitraveHost()
        h.dispatch(ShelfarchitraveEvent.SetBeam(600f))
        h.dispatch(ShelfarchitraveEvent.SetSpan(5000))
        assertEquals(1, h.stats.saggingCount)
        h.dispatch(ShelfarchitraveEvent.SetBeam(300f))
        assertEquals(1, h.stats.saggingCount)
    }
}
