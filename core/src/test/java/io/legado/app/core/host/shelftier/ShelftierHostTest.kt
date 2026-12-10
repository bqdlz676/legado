package io.legado.app.core.host.shelftier

import io.legado.app.core.host.shelftier.ShelftierEvent
import io.legado.app.core.host.shelftier.ShelftierHost
import io.legado.app.core.host.shelftier.ShelftierMark
import io.legado.app.core.host.shelftier.ShelftierStage
import io.legado.app.core.host.shelftier.ShelftierStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架层档状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelftierHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelftierHost()
        assertEquals(ShelftierStage.Empty, h.stage)
        assertEquals(0f, h.state.fitRatio, 1e-4f)
        assertFalse(h.state.squeezed)
    }

    @Test
    fun `set tier and book yields ready full ratio`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(120f))
        assertEquals(ShelftierStage.Ready, h.stage)
        assertEquals(1.0f, h.state.fitRatio, 1e-4f)
        assertFalse(h.state.squeezed)
    }

    @Test
    fun `ratio caps at one when tier tall and book short`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(450f))
        h.dispatch(ShelftierEvent.SetBook(80f))
        assertEquals(1.0f, h.state.fitRatio, 1e-4f)
        assertFalse(h.state.squeezed)
    }

    @Test
    fun `tier below min and above max are clamped and degraded`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(-5f))
        assertEquals(150f, h.state.spec.tierHeightMm, 1e-4f)
        h.dispatch(ShelftierEvent.SetTier(451f))
        assertEquals(450f, h.state.spec.tierHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelftierStage.Degraded, h.stage)
    }

    @Test
    fun `book below min and above max are clamped and degraded`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(-1f))
        assertEquals(80f, h.state.spec.tallestBookMm, 1e-4f)
        h.dispatch(ShelftierEvent.SetBook(421f))
        assertEquals(420f, h.state.spec.tallestBookMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelftierStage.Degraded, h.stage)
    }

    @Test
    fun `low ratio squeezes spine and degrades`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(150f))
        h.dispatch(ShelftierEvent.SetBook(420f))
        assertTrue(h.state.squeezed)
        assertEquals(1, h.stats.squeezedCount)
        assertEquals(ShelftierMark.SQUEEZED, h.lastMark)
        assertEquals(ShelftierStage.Degraded, h.stage)
    }

    @Test
    fun `second tier dispatch does not double count squeezed`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(150f))
        h.dispatch(ShelftierEvent.SetBook(420f))
        assertEquals(1, h.stats.squeezedCount)
        h.dispatch(ShelftierEvent.SetTier(200f))
        assertEquals(1, h.stats.squeezedCount)
    }

    @Test
    fun `squeeze boundary excludes exactly zero one ratio`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(285f))
        assertEquals(0.1f, h.state.fitRatio, 1e-4f)
        assertFalse(h.state.squeezed)
    }

    @Test
    fun `just below squeeze boundary squeezes`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(286f))
        assertTrue(h.state.squeezed)
    }

    @Test
    fun `repeated identical tier is idempotent`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(120f))
        h.dispatch(ShelftierEvent.SetTier(300f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelftierMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical book is idempotent`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(120f))
        h.dispatch(ShelftierEvent.SetBook(120f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelftierMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting book before tier stays empty`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetBook(120f))
        assertEquals(ShelftierStage.Empty, h.stage)
        assertEquals(120f, h.state.spec.tallestBookMm, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(120f))
        h.dispatch(ShelftierEvent.Reset)
        assertEquals(ShelftierStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite tier enters failed and later events are rejected`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(Float.NEGATIVE_INFINITY))
        assertEquals(ShelftierStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelftierEvent.SetTier(300f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftierMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite book enters failed`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetBook(Float.NaN))
        assertEquals(ShelftierStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(451f))
        h.dispatch(ShelftierEvent.SetBook(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelftierStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：层档高等于下限 150mm 不钳制，回读层高，不计 clamped。
    @Test
    fun `tier equal lower bound clamps neither`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(150f))
        assertEquals(150f, h.state.spec.tierHeightMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：最高书高等于上限 420mm 不钳制，回读书高，不计 clamped（挤压标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `book equal upper bound clamps neither`() {
        val h = ShelftierHost()
        h.dispatch(ShelftierEvent.SetTier(300f))
        h.dispatch(ShelftierEvent.SetBook(420f))
        assertEquals(420f, h.state.spec.tallestBookMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
