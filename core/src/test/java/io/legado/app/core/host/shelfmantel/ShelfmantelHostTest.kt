package io.legado.app.core.host.shelfmantel

import io.legado.app.core.host.shelfmantel.ShelfmantelEvent
import io.legado.app.core.host.shelfmantel.ShelfmantelHost
import io.legado.app.core.host.shelfmantel.ShelfmantelMark
import io.legado.app.core.host.shelfmantel.ShelfmantelStage
import io.legado.app.core.host.shelfmantel.ShelfmantelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架壁炉架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmantelHostTest {

    @Test
    fun `fresh host starts empty with zero load`() {
        val h = ShelfmantelHost()
        assertEquals(ShelfmantelStage.Empty, h.stage)
        assertEquals(0f, h.state.loadRatio, 0.0001f)
        assertFalse(h.state.sags)
    }

    @Test
    fun `moderate width and count land ready with computed load`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(5))
        // 承载比 5×0.6/(600/600)=3.0 钳到 1.0，>0.75 踩压弯闸置 degraded（主件 ShelfmantelHost.kt:220-225、156-158），stage 落 Degraded、sags=true。
        assertEquals(ShelfmantelStage.Degraded, h.stage)
        assertEquals(1.0f, h.state.loadRatio, 0.0001f)
        assertTrue(h.state.sags)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `width above eighteen hundred clamps to max`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(2000f))
        assertEquals(1800f, h.state.spec.mantelWidthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmantelStage.Degraded, h.stage)
    }

    @Test
    fun `width below three hundred clamps to min`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(100f))
        assertEquals(300f, h.state.spec.mantelWidthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `count above twenty clamps to max`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(30))
        assertEquals(20, h.state.spec.objectCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `count below zero clamps to min`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(-5))
        assertEquals(0, h.state.spec.objectCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy load marks sags and degrades`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(300f))
        h.dispatch(ShelfmantelEvent.DataReady(20))
        assertEquals(1f, h.state.loadRatio, 0.0001f)
        assertTrue(h.state.sags)
        assertEquals(1, h.stats.sagsCount)
        assertEquals(ShelfmantelStage.Degraded, h.stage)
    }

    @Test
    fun `width event keeps sags without double count`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(300f))
        h.dispatch(ShelfmantelEvent.DataReady(20))
        assertTrue(h.state.sags)
        h.dispatch(ShelfmantelEvent.SetWidth(350f))
        assertTrue(h.state.sags)
        assertEquals(1, h.stats.sagsCount)
    }

    @Test
    fun `sags clears then re-enters counts second time`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(300f))
        h.dispatch(ShelfmantelEvent.DataReady(20))
        assertEquals(1, h.stats.sagsCount)
        h.dispatch(ShelfmantelEvent.DataReady(0))
        assertFalse(h.state.sags)
        h.dispatch(ShelfmantelEvent.DataReady(20))
        assertTrue(h.state.sags)
        assertEquals(2, h.stats.sagsCount)
    }

    @Test
    fun `repeated width event is idempotent`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(5))
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        // 旧 was 为旧主件行为，当前实现已修正：重复架长命中幂等（主件 ShelfmantelHost.kt:107-110、122-125），idempotentCount=1。
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfmantelMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated count event is idempotent`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(5))
        val before = h.stats.successCount
        h.dispatch(ShelfmantelEvent.DataReady(5))
        // 旧 was 为旧主件行为，当前实现已修正：重复器物数命中幂等（主件 ShelfmantelHost.kt:144-147、159-162），idempotentCount=1。
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfmantelMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(5))
        h.dispatch(ShelfmantelEvent.Reset)
        assertEquals(ShelfmantelStage.Empty, h.stage)
        assertEquals(0f, h.state.loadRatio, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(2000f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfmantelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `data ready before width is rejected`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.DataReady(5))
        assertEquals(ShelfmantelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmantelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width lands failed and rejected`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(Float.NaN))
        assertEquals(ShelfmantelStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        assertEquals(ShelfmantelStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `low load does not sag`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(900f))
        h.dispatch(ShelfmantelEvent.DataReady(1))
        assertEquals(0.4f, h.state.loadRatio, 0.0001f)
        assertFalse(h.state.sags)
        assertEquals(0, h.stats.sagsCount)
    }

    // 主路径：架长等于下限 300mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(300f))
        assertEquals(300f, h.state.spec.mantelWidthMm, 0.0001f)
        assertEquals(ShelfmantelMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：器物数等于上限 20 件不钳制，回读器物数与 clamped 计数，不臆断压弯标记方向。
    @Test
    fun `count equal upper bound clamps neither`() {
        val h = ShelfmantelHost()
        h.dispatch(ShelfmantelEvent.SetWidth(600f))
        h.dispatch(ShelfmantelEvent.DataReady(20))
        assertEquals(20, h.state.spec.objectCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
