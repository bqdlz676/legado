package io.legado.app.core.host.shelfhinge

import io.legado.app.core.host.shelfhinge.ShelfhingeEvent
import io.legado.app.core.host.shelfhinge.ShelfhingeHost
import io.legado.app.core.host.shelfhinge.ShelfhingeMark
import io.legado.app.core.host.shelfhinge.ShelfhingeStage
import io.legado.app.core.host.shelfhinge.ShelfhingeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书铰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfhingeHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfhingeHost()
        assertEquals(ShelfhingeStage.Empty, h.stage)
        assertEquals(0f, h.state.loadRatio, 1e-4f)
        assertFalse(h.state.doubleHinge)
    }

    @Test
    fun `set open yields ready and load ratio sixty five`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        h.dispatch(ShelfhingeEvent.SetWeight(3f))
        assertEquals(ShelfhingeStage.Ready, h.stage)
        assertEquals(0.65f, h.state.loadRatio, 1e-4f)
        assertFalse(h.state.doubleHinge)
    }

    @Test
    fun `load ratio caps at one under heavy wide open book`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(180f))
        h.dispatch(ShelfhingeEvent.SetWeight(8f))
        assertEquals(1f, h.state.loadRatio, 1e-4f)
    }

    @Test
    fun `open below min and above max are clamped and degraded`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(-10f))
        assertEquals(0f, h.state.spec.openDeg, 1e-4f)
        h.dispatch(ShelfhingeEvent.SetOpen(200f))
        assertEquals(180f, h.state.spec.openDeg, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfhingeStage.Degraded, h.stage)
    }

    @Test
    fun `weight below min and above max are clamped and degraded`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        h.dispatch(ShelfhingeEvent.SetWeight(0.01f))
        assertEquals(0.05f, h.state.spec.bookWeightKg, 1e-4f)
        h.dispatch(ShelfhingeEvent.SetWeight(10f))
        assertEquals(8f, h.state.spec.bookWeightKg, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfhingeStage.Degraded, h.stage)
    }

    @Test
    fun `wide open heavy book triggers double hinge and degrades`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(160f))
        h.dispatch(ShelfhingeEvent.SetWeight(5f))
        assertTrue(h.state.doubleHinge)
        assertEquals(1, h.stats.doubleHingeCount)
        assertEquals(ShelfhingeMark.DOUBLE_HINGE, h.lastMark)
        assertEquals(ShelfhingeStage.Degraded, h.stage)
    }

    @Test
    fun `open event keeps double hinge without double count`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(160f))
        h.dispatch(ShelfhingeEvent.SetWeight(5f))
        assertTrue(h.state.doubleHinge)
        h.dispatch(ShelfhingeEvent.SetOpen(170f))
        assertTrue(h.state.doubleHinge)
        assertEquals(1, h.stats.doubleHingeCount)
    }

    @Test
    fun `double hinge clears then re-enters counts second time`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(160f))
        h.dispatch(ShelfhingeEvent.SetWeight(5f))
        assertEquals(1, h.stats.doubleHingeCount)
        h.dispatch(ShelfhingeEvent.SetWeight(4.5f))
        assertFalse(h.state.doubleHinge)
        h.dispatch(ShelfhingeEvent.SetWeight(5f))
        assertTrue(h.state.doubleHinge)
        assertEquals(2, h.stats.doubleHingeCount)
    }

    @Test
    fun `double hinge boundary excludes equal thresholds`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(150f))
        h.dispatch(ShelfhingeEvent.SetWeight(5f))
        assertFalse(h.state.doubleHinge)
        h.dispatch(ShelfhingeEvent.SetOpen(160f))
        h.dispatch(ShelfhingeEvent.SetWeight(4.5f))
        assertFalse(h.state.doubleHinge)
    }

    @Test
    fun `repeated identical open is idempotent`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        h.dispatch(ShelfhingeEvent.SetWeight(3f))
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfhingeMark.IDEMPOTENT, h.lastMark)
        // 两条合规事件各计一次 success：幂等早退在 when 之前（主件 ShelfhingeHost.kt:122-126），不再增 successCount。
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical weight is idempotent`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        h.dispatch(ShelfhingeEvent.SetWeight(3f))
        h.dispatch(ShelfhingeEvent.SetWeight(3f))
        // 旧 was 为旧主件行为，当前实现已修正：重复书重命中幂等（主件 ShelfhingeHost.kt:158-162），idempotentCount=1。
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfhingeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting weight before open stays empty`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetWeight(3f))
        // 旧 was 为旧主件行为，当前实现已修正：未设角度 refreshStage 仍落 Empty（主件 ShelfhingeHost.kt:217-221）。
        assertEquals(ShelfhingeStage.Empty, h.stage)
        assertEquals(3f, h.state.spec.bookWeightKg, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        h.dispatch(ShelfhingeEvent.SetWeight(3f))
        h.dispatch(ShelfhingeEvent.Reset)
        assertEquals(ShelfhingeStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite open enters failed and later events are rejected`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfhingeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhingeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite weight enters failed`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetWeight(Float.NaN))
        assertEquals(ShelfhingeStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(200f))
        h.dispatch(ShelfhingeEvent.SetWeight(5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfhingeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：开合角度等于下限 0° 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `open equal lower bound clamps neither`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(0f))
        assertEquals(0f, h.state.spec.openDeg, 1e-4f)
        assertEquals(ShelfhingeMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：书重等于上限 8kg 不钳制，不计 clamped。
    @Test
    fun `weight equal upper bound clamps neither`() {
        val h = ShelfhingeHost()
        h.dispatch(ShelfhingeEvent.SetOpen(90f))
        h.dispatch(ShelfhingeEvent.SetWeight(8f))
        assertEquals(8f, h.state.spec.bookWeightKg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
