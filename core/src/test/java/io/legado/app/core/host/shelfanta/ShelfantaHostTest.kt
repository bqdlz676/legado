package io.legado.app.core.host.shelfanta

import io.legado.app.core.host.shelfanta.ShelfantaEvent
import io.legado.app.core.host.shelfanta.ShelfantaHost
import io.legado.app.core.host.shelfanta.ShelfantaMark
import io.legado.app.core.host.shelfanta.ShelfantaStage
import io.legado.app.core.host.shelfanta.ShelfantaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壁柱端头状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfantaHostTest {

    @Test
    fun `fresh host starts empty with zero closure and no collision`() {
        val h = ShelfantaHost()
        assertEquals(ShelfantaStage.Empty, h.stage)
        assertEquals(0f, h.state.closure, 1e-4f)
        assertFalse(h.state.collided)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(24f))
        assertTrue(h.stage != ShelfantaStage.Empty)
        assertEquals(24f, h.state.spec.endWidthMm, 1e-4f)
    }

    @Test
    fun `full width and zero taper land ready without collision`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0f))
        // 260/260×0.6 + (1−0)×0.4 = 0.6 + 0.4 = 1.0，不碰撞。
        assertEquals(1.0f, h.state.closure, 1e-4f)
        assertFalse(h.state.collided)
        assertEquals(ShelfantaStage.Ready, h.stage)
    }

    @Test
    fun `closure blends width and taper parts`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(130f))
        h.dispatch(ShelfantaEvent.SetTaper(0.3f))
        // 130/260×0.6 + (1−0.3)×0.4 = 0.3 + 0.28 = 0.58。
        assertEquals(0.58f, h.state.closure, 1e-4f)
    }

    @Test
    fun `width below twenty clamps to twenty and counts clamped`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(10f))
        assertEquals(20f, h.state.spec.endWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfantaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfantaStage.Degraded, h.stage)
    }

    @Test
    fun `width above two hundred sixty clamps to two hundred sixty`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(300f))
        assertEquals(260f, h.state.spec.endWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `taper below zero clamps to zero`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(-0.2f))
        assertEquals(0f, h.state.spec.taperRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfantaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `taper above sixty hundredths clamps to sixty hundredths`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0.8f))
        assertEquals(0.6f, h.state.spec.taperRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `taper over forty five hundredths is flagged collided`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0.5f))
        // 0.6 + (1−0.5)×0.4 = 0.6 + 0.2 = 0.8。
        assertTrue(h.state.collided)
        assertEquals(1, h.stats.collidedCount)
        assertEquals(ShelfantaMark.COLLIDED, h.lastMark)
        assertEquals(ShelfantaStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing width after collision does not double count collision`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0.5f))
        assertEquals(1, h.stats.collidedCount)
        // 二次下发同态端宽：碰撞由收分率已成立，端宽事件只回读快照，计数不再增加。
        h.dispatch(ShelfantaEvent.SetWidth(250f))
        assertTrue(h.state.collided)
        assertEquals(1, h.stats.collidedCount)
    }

    @Test
    fun `taper exactly forty five hundredths does not collide`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0.45f))
        // 0.6 + (1−0.45)×0.4 = 0.6 + 0.22 = 0.82，严格大于才判碰撞。
        assertEquals(0.82f, h.state.closure, 1e-4f)
        assertFalse(h.state.collided)
        assertEquals(0, h.stats.collidedCount)
    }

    @Test
    fun `repeating same width and taper is idempotent`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(130f))
        h.dispatch(ShelfantaEvent.SetTaper(0.3f))
        h.dispatch(ShelfantaEvent.SetWidth(130f))
        h.dispatch(ShelfantaEvent.SetTaper(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfantaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.58f, h.state.closure, 1e-4f)
    }

    @Test
    fun `taper before width is rejected and stays empty`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetTaper(0.3f))
        assertEquals(ShelfantaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfantaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(Float.NaN))
        assertEquals(ShelfantaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfantaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite taper enters failed`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(Float.POSITIVE_INFINITY))
        assertEquals(ShelfantaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0f))
        h.dispatch(ShelfantaEvent.Reset)
        assertEquals(ShelfantaStage.Empty, h.stage)
        assertEquals(0f, h.state.closure, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(300f))
        h.dispatch(ShelfantaEvent.SetWidth(130f))
        assertEquals(ShelfantaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(300f))
        h.dispatch(ShelfantaEvent.SetTaper(0.5f))
        h.dispatch(ShelfantaEvent.SetTaper(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["collidedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfantaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：端头宽等于下限 20 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(20f))
        assertEquals(20f, h.state.spec.endWidthMm, 1e-4f)
        assertEquals(ShelfantaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：收分率等于上限 0.6 不钳制，不计 clamped。
    @Test
    fun `taper equal upper bound clamps neither`() {
        val h = ShelfantaHost()
        h.dispatch(ShelfantaEvent.SetWidth(260f))
        h.dispatch(ShelfantaEvent.SetTaper(0.6f))
        assertEquals(0.6f, h.state.spec.taperRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
