package io.legado.app.core.host.shelfseat

import io.legado.app.core.host.shelfseat.ShelfseatEvent
import io.legado.app.core.host.shelfseat.ShelfseatHost
import io.legado.app.core.host.shelfseat.ShelfseatMark
import io.legado.app.core.host.shelfseat.ShelfseatStage
import io.legado.app.core.host.shelfseat.ShelfseatStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架座凳状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfseatHostTest {

    @Test
    fun `fresh host starts empty with zero comfort`() {
        val h = ShelfseatHost()
        assertEquals(ShelfseatStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 0.0001f)
        assertFalse(h.state.needsBack)
    }

    @Test
    fun `moderate height and width land ready with computed comfort`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        assertEquals(ShelfseatStage.Ready, h.stage)
        assertEquals(0.8666667f, h.state.comfort, 0.0001f)
        assertFalse(h.state.needsBack)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `height above five twenty clamps to max`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(600f))
        assertEquals(520f, h.state.spec.seatHeightMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below three fifty clamps to min`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(200f))
        assertEquals(350f, h.state.spec.seatHeightMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width above six hundred clamps to max`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(700f))
        assertEquals(600f, h.state.spec.seatWidthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below two eighty clamps to min`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(100f))
        assertEquals(280f, h.state.spec.seatWidthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `low comfort seat marks needs back and degrades`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(520f))
        h.dispatch(ShelfseatEvent.SetWidth(280f))
        assertEquals(0.1866667f, h.state.comfort, 0.0001f)
        assertTrue(h.state.needsBack)
        assertEquals(1, h.stats.needsBackCount)
        assertEquals(ShelfseatStage.Degraded, h.stage)
    }

    @Test
    fun `comfort exactly zero three does not need back`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(520f))
        h.dispatch(ShelfseatEvent.SetWidth(450f))
        assertEquals(0.3f, h.state.comfort, 0.0001f)
        assertFalse(h.state.needsBack)
        assertEquals(0, h.stats.needsBackCount)
        assertEquals(ShelfseatStage.Ready, h.stage)
    }

    @Test
    fun `repeated height event is idempotent`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfseatMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated width event is idempotent`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        val before = h.stats.successCount
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfseatMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        h.dispatch(ShelfseatEvent.Reset)
        assertEquals(ShelfseatStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(600f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfseatStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set width before height is rejected`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        assertEquals(ShelfseatStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfseatMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height lands failed and rejected`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(Float.NaN))
        assertEquals(ShelfseatStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ShelfseatEvent.SetWidth(400f))
        assertEquals(ShelfseatStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `ideal height and full width reach max comfort`() {
        val h = ShelfseatHost()
        h.dispatch(ShelfseatEvent.SetHeight(430f))
        h.dispatch(ShelfseatEvent.SetWidth(600f))
        assertEquals(1f, h.state.comfort, 0.0001f)
        assertFalse(h.state.needsBack)
    }
}
