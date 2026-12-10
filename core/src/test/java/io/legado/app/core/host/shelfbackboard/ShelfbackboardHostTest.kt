package io.legado.app.core.host.shelfbackboard

import io.legado.app.core.host.shelfbackboard.ShelfbackboardEvent
import io.legado.app.core.host.shelfbackboard.ShelfbackboardHost
import io.legado.app.core.host.shelfbackboard.ShelfbackboardMark
import io.legado.app.core.host.shelfbackboard.ShelfbackboardStage
import io.legado.app.core.host.shelfbackboard.ShelfbackboardStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架背板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbackboardHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfbackboardHost()
        assertEquals(ShelfbackboardStage.Empty, h.stage)
        assertEquals(0f, h.state.rigidity, 1e-4f)
        assertFalse(h.state.needsMidBrace)
    }

    @Test
    fun `moderate thickness and width land ready with computed rigidity`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        assertEquals(ShelfbackboardStage.Ready, h.stage)
        assertEquals(0.5f, h.state.rigidity, 1e-4f)
        assertFalse(h.state.needsMidBrace)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `thickness below min and above max are clamped and degraded`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(-2f))
        assertEquals(3f, h.state.spec.thicknessMm, 1e-4f)
        h.dispatch(ShelfbackboardEvent.SetThickness(40f))
        assertEquals(25f, h.state.spec.thicknessMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfbackboardStage.Degraded, h.stage)
    }

    @Test
    fun `width below min and above max are clamped and degraded`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        h.dispatch(ShelfbackboardEvent.SetWidth(100f))
        assertEquals(300f, h.state.spec.cabinetWidthMm, 1e-4f)
        h.dispatch(ShelfbackboardEvent.SetWidth(3000f))
        assertEquals(2400f, h.state.spec.cabinetWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfbackboardStage.Degraded, h.stage)
    }

    @Test
    fun `thin narrow board needs mid brace and degrades`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(3f))
        h.dispatch(ShelfbackboardEvent.SetWidth(2400f))
        assertTrue(h.state.needsMidBrace)
        // 旧 was 为旧主件行为，当前实现已修正：中撑 false→true 边沿累计（主件 ShelfbackboardHost.kt:192-196），同态再发不双计，计数保持 1。
        assertEquals(1, h.stats.midBraceCount)
        assertEquals(ShelfbackboardMark.MID_BRACE, h.lastMark)
        assertEquals(ShelfbackboardStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing width after mid brace does not double count`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(3f))
        h.dispatch(ShelfbackboardEvent.SetWidth(2400f))
        assertEquals(1, h.stats.midBraceCount)
        // 同态再发柜宽：中撑仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfbackboardEvent.SetWidth(2000f))
        assertTrue(h.state.needsMidBrace)
        assertEquals(1, h.stats.midBraceCount)
    }

    @Test
    fun `boundary excludes exactly zero four rigidity from mid brace`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(14.2857f))
        h.dispatch(ShelfbackboardEvent.SetWidth(2400f))
        assertEquals(0.4f, h.state.rigidity, 1e-3f)
        assertFalse(h.state.needsMidBrace)
    }

    @Test
    fun `repeated identical thickness is idempotent`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfbackboardMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical width is idempotent`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfbackboardMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting width before thickness stays empty`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        assertEquals(ShelfbackboardStage.Empty, h.stage)
        assertEquals(1200f, h.state.spec.cabinetWidthMm, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        h.dispatch(ShelfbackboardEvent.Reset)
        assertEquals(ShelfbackboardStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite thickness enters failed and later events are rejected`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfbackboardStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfbackboardEvent.SetThickness(12.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbackboardMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetWidth(Float.NaN))
        assertEquals(ShelfbackboardStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `thick wide board is not mid brace`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(25f))
        h.dispatch(ShelfbackboardEvent.SetWidth(300f))
        assertEquals(0.9625f, h.state.rigidity, 1e-4f)
        assertFalse(h.state.needsMidBrace)
        assertEquals(0, h.stats.midBraceCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(40f))
        h.dispatch(ShelfbackboardEvent.SetWidth(1200f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfbackboardStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：板厚等于下限 3mm 不钳制，回读 3、不计 clamped（中撑闸门另判，不臆断标记方向）。
    @Test
    fun `thickness equal lower bound clamps neither`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(3f))
        assertEquals(3f, h.state.spec.thicknessMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：柜宽等于下限 300mm 不钳制，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfbackboardHost()
        h.dispatch(ShelfbackboardEvent.SetThickness(25f))
        h.dispatch(ShelfbackboardEvent.SetWidth(300f))
        assertEquals(300f, h.state.spec.cabinetWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
