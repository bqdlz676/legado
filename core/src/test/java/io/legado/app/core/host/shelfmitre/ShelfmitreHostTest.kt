package io.legado.app.core.host.shelfmitre

import io.legado.app.core.host.shelfmitre.ShelfmitreEvent
import io.legado.app.core.host.shelfmitre.ShelfmitreHost
import io.legado.app.core.host.shelfmitre.ShelfmitreMark
import io.legado.app.core.host.shelfmitre.ShelfmitreStage
import io.legado.app.core.host.shelfmitre.ShelfmitreStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架斜接角状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmitreHostTest {

    @Test
    fun `fresh host starts empty with zero tightness and no crack`() {
        val h = ShelfmitreHost()
        assertEquals(ShelfmitreStage.Empty, h.stage)
        assertEquals(0f, h.state.tightness, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `ideal angle and full length reach full tightness without crack`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(300f))
        // 45° 角度项拿满 0.7，300mm 长度项拿满 0.3，合计 1.0。
        assertEquals(1f, h.state.tightness, 1e-4f)
        assertFalse(h.state.cracked)
        assertEquals(ShelfmitreStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `extreme angle and short joint crack`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(60f))
        h.dispatch(ShelfmitreEvent.SetLength(20f))
        // 60° 偏离 15°，角度项归零；20mm 长度项 = 20/300×0.3 ≈ 0.02，低于 0.3 开裂。
        assertEquals(0.02f, h.state.tightness, 1e-3f)
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
        assertEquals(ShelfmitreMark.CRACKED, h.lastMark)
        assertEquals(ShelfmitreStage.Degraded, h.stage)
    }

    @Test
    fun `tightness exactly zero point three does not crack`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(30f))
        h.dispatch(ShelfmitreEvent.SetLength(300f))
        // 30° 角度项归零，长度项 0.3；闸门严格小于，等号不判开裂。
        assertEquals(0.3f, h.state.tightness, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `angle below thirty clamps to thirty and counts clamped`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(20f))
        assertEquals(30f, h.state.spec.mitreAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmitreMark.CLAMPED, h.lastMark)
        assertEquals(ShelfmitreStage.Degraded, h.stage)
    }

    @Test
    fun `angle above sixty clamps to sixty`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(70f))
        assertEquals(60f, h.state.spec.mitreAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmitreMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `length below twenty clamps to twenty`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(10f))
        assertEquals(20f, h.state.spec.jointLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        // 45° 角度项 0.7 + 20/300×0.3 ≈ 0.72，不开裂。
        assertEquals(0.72f, h.state.tightness, 1e-3f)
    }

    @Test
    fun `length above three hundred clamps to three hundred`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(500f))
        assertEquals(300f, h.state.spec.jointLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1f, h.state.tightness, 1e-4f)
    }

    @Test
    fun `repeating same angle and length is idempotent`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(120f))
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(120f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfmitreMark.IDEMPOTENT, h.lastMark)
        // 45° 角度项 0.7 + 120/300×0.3 = 0.7 + 0.12 = 0.82。
        assertEquals(0.82f, h.state.tightness, 1e-3f)
    }

    @Test
    fun `length before angle is rejected and stays empty`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetLength(120f))
        assertEquals(ShelfmitreStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmitreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite angle enters failed and later events are rejected`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetAngle(Float.NaN))
        assertEquals(ShelfmitreStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmitreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite angle enters failed`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(Float.POSITIVE_INFINITY))
        assertEquals(ShelfmitreStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(300f))
        h.dispatch(ShelfmitreEvent.Reset)
        assertEquals(ShelfmitreStage.Empty, h.stage)
        // Reset 把角/长复位到下限（30° / 20mm），严密度按口径重算：角度项 0 + 20/300×0.3 ≈ 0.02，并非归零。
        assertEquals(0.02f, h.state.tightness, 1e-3f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(20f))
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        assertEquals(ShelfmitreStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(20f))
        h.dispatch(ShelfmitreEvent.SetLength(120f))
        h.dispatch(ShelfmitreEvent.SetLength(120f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfmitreStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：斜接角等于下限 30° 不钳制，回读角度与 clamped 计数，不臆断开裂标记方向。
    @Test
    fun `angle equal lower bound clamps neither`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(30f))
        assertEquals(30f, h.state.spec.mitreAngleDeg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：接缝长等于上限 300mm 不钳制，不计 clamped。
    @Test
    fun `length equal upper bound clamps neither`() {
        val h = ShelfmitreHost()
        h.dispatch(ShelfmitreEvent.SetAngle(45f))
        h.dispatch(ShelfmitreEvent.SetLength(300f))
        assertEquals(300f, h.state.spec.jointLengthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
