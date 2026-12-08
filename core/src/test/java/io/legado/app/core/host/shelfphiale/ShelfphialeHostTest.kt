package io.legado.app.core.host.shelfphiale

import io.legado.app.core.host.shelfphiale.ShelfphialeEvent
import io.legado.app.core.host.shelfphiale.ShelfphialeHost
import io.legado.app.core.host.shelfphiale.ShelfphialeMark
import io.legado.app.core.host.shelfphiale.ShelfphialeStage
import io.legado.app.core.host.shelfphiale.ShelfphialeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浅盘托单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class ShelfphialeHostTest {

    private fun host() = ShelfphialeHost()

    @Test
    fun `fresh host starts empty with zero grip and not slipping`() {
        val h = host()
        assertEquals(ShelfphialeStage.Empty, h.stage)
        assertEquals(0f, h.state.grip, 1e-4f)
        assertFalse(h.state.slipping)
        assertEquals(ShelfphialeStats.Empty, h.stats)
    }

    @Test
    fun `set dia only lands ready with depth term neutral`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        assertEquals(ShelfphialeStage.Ready, h.stage)
        assertEquals(100, h.state.spec.dishDiaMm)
        assertEquals(0, h.state.spec.dishDepthMm)
        assertEquals(0f, h.state.grip, 1e-4f)
        assertFalse(h.state.slipping)
    }

    @Test
    fun `baseline dia one hundred depth ten grips thirty and does not slip`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(10))
        // 10/100 = 0.1，×3 = 0.3。
        assertEquals(0.3f, h.state.grip, 1e-4f)
        assertFalse(h.state.slipping)
        assertEquals(ShelfphialeStage.Ready, h.stage)
    }

    @Test
    fun `baseline dia one hundred depth five slips`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(5))
        // 5/100 = 0.05 < 0.08，易滑。
        assertTrue(h.state.slipping)
        assertEquals(ShelfphialeStage.Degraded, h.stage)
        assertEquals(ShelfphialeMark.SLIPPING, h.lastMark)
        assertEquals(1, h.stats.slippingCount)
    }

    @Test
    fun `boundary ratio zero point zero eight does not slip`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(8))
        // 8/100 = 0.08，不满足严格小于。
        assertFalse(h.state.slipping)
        assertEquals(ShelfphialeStage.Ready, h.stage)
        assertEquals(0.24f, h.state.grip, 1e-4f)
    }

    @Test
    fun `baseline dia sixty depth one twenty caps grip at one`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(60))
        h.dispatch(ShelfphialeEvent.SetDepth(120))
        // 120/60 = 2，×3 = 6，取上限 1。
        assertEquals(1f, h.state.grip, 1e-4f)
        assertFalse(h.state.slipping)
    }

    @Test
    fun `dia below lower bound clamps to sixty`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(20))
        assertEquals(60, h.state.spec.dishDiaMm)
        assertEquals(ShelfphialeStage.Degraded, h.stage)
        assertEquals(ShelfphialeMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dia above upper bound clamps to four hundred`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(500))
        assertEquals(400, h.state.spec.dishDiaMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below lower bound clamps to five`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(1))
        assertEquals(5, h.state.spec.dishDepthMm)
        assertEquals(ShelfphialeStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above upper bound clamps to one twenty`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(200))
        assertEquals(120, h.state.spec.dishDepthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeat same dia is idempotent without success count`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDia(100))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(ShelfphialeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same depth is idempotent`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(10))
        h.dispatch(ShelfphialeEvent.SetDepth(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `depth before dia rejected and stays empty`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDepth(10))
        assertEquals(ShelfphialeStage.Empty, h.stage)
        assertEquals(ShelfphialeMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.dishDepthMm)
    }

    @Test
    fun `reset returns to empty keeping accumulated stats`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(20))
        h.dispatch(ShelfphialeEvent.SetDepth(10))
        h.dispatch(ShelfphialeEvent.Reset)
        assertEquals(ShelfphialeStage.Empty, h.stage)
        assertEquals(0, h.state.spec.dishDiaMm)
        assertEquals(0, h.state.spec.dishDepthMm)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot exposes stable keys and empty baseline all zero`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("eventTotal"))
        assertTrue(snapshot.containsKey("clampedCount"))
        assertTrue(snapshot.containsKey("slippingCount"))
        assertTrue(snapshot.containsKey("idempotentCount"))
        assertTrue(snapshot.containsKey("successCount"))
        val emptySnap = ShelfphialeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：盘径等于下限 60mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `dia equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(60))
        assertEquals(60, h.state.spec.dishDiaMm)
        assertEquals(ShelfphialeMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：盘深等于上限 120mm 不钳制，回读盘深，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(120))
        assertEquals(120, h.state.spec.dishDepthMm)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining slipping on depth event does not increment count again`() {
        val h = host()
        h.dispatch(ShelfphialeEvent.SetDia(100))
        h.dispatch(ShelfphialeEvent.SetDepth(5))
        assertEquals(1, h.stats.slippingCount)
        h.dispatch(ShelfphialeEvent.SetDepth(6))
        assertEquals(1, h.stats.slippingCount)
        assertTrue(h.state.slipping)
    }
}
