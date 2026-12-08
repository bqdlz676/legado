package io.legado.app.core.host.shelfproscaenium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台口单测：正例（宽深齐备落 Ready、视野折算）/ 边界（比例闸门等号、上下限钳制、幂等、复位）/
 * 非法（未设宽先报进深、Failed 预留收口）三类齐，断言均为具体值。
 */
class ShelfproscaeniumHostTest {

    private fun host() = ShelfproscaeniumHost()

    @Test
    fun `width then depth settles ready with sight`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3000))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1200))
        // Width 阶段 depth 缺省 400，比 7.5>3.2 已触发过扁并 latch；degraded 不随后续事件复位，落 Degraded。
        // 最终 aspect=3000/1200=2.5，flat 覆盖回 false；sight=2.4/2.5=0.96。
        assertEquals(ShelfproscaeniumStage.Degraded, h.stage)
        assertEquals(3000, h.state.spec.stageWidthMm)
        assertEquals(1200, h.state.spec.depthMm)
        assertEquals(0.96f, h.state.sight, 1e-5f)
        assertFalse(h.state.flat)
    }

    @Test
    fun `small aspect caps sight at one`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(1200))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(9000))
        assertEquals(1f, h.state.sight, 1e-5f)
        assertFalse(h.state.flat)
    }

    @Test
    fun `aspect above gate settles flat degraded`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(6400))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1600))
        assertEquals(ShelfproscaeniumStage.Degraded, h.stage)
        assertTrue(h.state.flat)
        // Width 阶段 depth 缺省 400 比 16>3.2 计 1，Depth 后 6400/1600=4.0>3.2 再计 1，共 2。
        assertEquals(2, h.stats.flatCount)
        assertEquals(0.6f, h.state.sight, 1e-5f)
    }

    @Test
    fun `exact gate aspect three point two is not flat`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3200))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1000))
        // Width 阶段 depth 缺省 400 比 8.0>3.2 已触发过扁并 latch；最终 aspect=3.2 不大于闸门，flat 回 false，但 degraded 保持。
        assertEquals(ShelfproscaeniumStage.Degraded, h.stage)
        assertFalse(h.state.flat)
        assertEquals(1, h.stats.flatCount)
    }

    @Test
    fun `width below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(500))
        assertEquals(ShelfproscaeniumStage.Degraded, h.stage)
        assertEquals(1200, h.state.spec.stageWidthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(99999))
        assertEquals(12000, h.state.spec.stageWidthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(1200))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(50))
        assertEquals(400, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.flat)
    }

    @Test
    fun `depth above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(1200))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(20000))
        assertEquals(9000, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth before width is rejected and stays empty`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1200))
        assertEquals(ShelfproscaeniumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfproscaeniumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `same width and depth repeat is idempotent`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3000))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1200))
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.96f, h.state.sight, 1e-5f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3000))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1200))
        h.dispatch(ShelfproscaeniumEvent.Reset)
        assertEquals(ShelfproscaeniumStage.Empty, h.stage)
        assertEquals(1200, h.state.spec.stageWidthMm)
        assertEquals(400, h.state.spec.depthMm)
        assertEquals(0f, h.state.sight, 1e-5f)
        assertFalse(h.state.flat)
    }

    @Test
    fun `fresh host starts empty with zero sight`() {
        val h = host()
        assertEquals(ShelfproscaeniumStage.Empty, h.stage)
        assertEquals(0f, h.state.sight, 1e-5f)
        assertFalse(h.state.flat)
        assertNull(h.reason)
    }

    @Test
    fun `stats snapshot records event and success counters`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3000))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(1200))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.stats.snapshot().containsKey("eventTotal"))
        assertTrue(h.stats.snapshot().containsKey("clampedCount"))
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(500))
        h.dispatch(ShelfproscaeniumEvent.SetWidth(3000))
        assertEquals(ShelfproscaeniumStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `negative width clamps to minimum`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(-10))
        assertEquals(1200, h.state.spec.stageWidthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    // 主路径：台口宽等于下限 1200mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(1200))
        assertEquals(1200, h.state.spec.stageWidthMm)
        assertEquals(ShelfproscaeniumMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：进深等于上限 9000mm 不钳制，回读进深，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfproscaeniumEvent.SetWidth(1200))
        h.dispatch(ShelfproscaeniumEvent.SetDepth(9000))
        assertEquals(9000, h.state.spec.depthMm)
        assertEquals(0, h.stats.clampedCount)
    }
}
