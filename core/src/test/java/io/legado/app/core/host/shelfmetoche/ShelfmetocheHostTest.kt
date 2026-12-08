package io.legado.app.core.host.shelfmetoche

import io.legado.app.core.host.shelfmetoche.MetocheEvent
import io.legado.app.core.host.shelfmetoche.MetocheMark
import io.legado.app.core.host.shelfmetoche.MetocheStage
import io.legado.app.core.host.shelfmetoche.ShelfmetocheHost
import io.legado.app.core.host.shelfmetoche.ShelfmetocheStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 层间对齐状态机单测：断言均为具体值——改坏行为即变红。 */
class ShelfmetocheHostTest {
    @Test
    fun `fresh host starts empty with zero offsets`() {
        val h = ShelfmetocheHost()
        assertEquals(MetocheStage.Empty, h.stage)
        assertEquals(0f, h.state.firstOffset, 1e-6f)
        assertTrue(h.state.aligned)
    }
    @Test
    fun `one pixel shift within tolerance stays aligned`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(2f))
        h.dispatch(MetocheEvent.SetUpper(listOf(0f, 40f, 80f)))
        h.dispatch(MetocheEvent.SetLower(listOf(1f, 41f, 81f)))
        h.dispatch(MetocheEvent.Align)
        assertEquals(1f, h.state.firstOffset, 1e-6f)
        assertEquals(1f, h.state.lastOffset, 1e-6f)
        assertEquals(1f, h.state.correctionPx, 1e-6f)
        assertTrue(h.state.aligned)
        assertEquals(1, h.stats.alignedCount)
        assertEquals(MetocheStage.Ready, h.stage)
    }
    @Test
    fun `shift under half pixel tolerance is misaligned`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(0.5f))
        h.dispatch(MetocheEvent.SetUpper(listOf(0f, 40f, 80f)))
        h.dispatch(MetocheEvent.SetLower(listOf(1f, 41f, 81f)))
        h.dispatch(MetocheEvent.Align)
        assertFalse(h.state.aligned)
        assertEquals(1, h.stats.misalignedCount)
        assertEquals(MetocheMark.MISALIGNED, h.lastMark)
        assertEquals(MetocheStage.Degraded, h.stage)
    }
    @Test
    fun `correction averages first four and last minus two`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(10f))
        h.dispatch(MetocheEvent.SetUpper(listOf(0f, 40f)))
        h.dispatch(MetocheEvent.SetLower(listOf(4f, 38f)))
        h.dispatch(MetocheEvent.Align)
        assertEquals(4f, h.state.firstOffset, 1e-6f)
        assertEquals(-2f, h.state.lastOffset, 1e-6f)
        assertEquals(1f, h.state.correctionPx, 1e-6f)
    }
    @Test
    fun `empty upper layer align is rejected`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetUpper(emptyList()))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MetocheMark.REJECTED, h.lastMark)
    }
    @Test
    fun `length mismatch align is rejected`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetUpper(listOf(0f, 40f)))
        h.dispatch(MetocheEvent.SetLower(listOf(1f)))
        h.dispatch(MetocheEvent.Align)
        assertEquals(1, h.stats.rejectedCount)
        // 旧 was 为旧主件行为，当前实现已修正：错长被拒、layersSet=false，refreshStage 落 Empty（主件 ShelfmetocheHost.kt:104、146-149）。
        assertEquals(MetocheStage.Empty, h.stage)
    }
    @Test
    fun `negative tolerance clamps to zero and counts clamped`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(-3f))
        assertEquals(0f, h.state.correctionPx, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(MetocheStage.Empty, h.stage)
    }
    @Test
    fun `non finite position fails the host`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetUpper(listOf(Float.NaN)))
        assertEquals(MetocheStage.Failed, h.stage)
        assertEquals(MetocheMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }
    @Test
    fun `single element layer shares first and last offset`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(10f))
        h.dispatch(MetocheEvent.SetUpper(listOf(0f)))
        h.dispatch(MetocheEvent.SetLower(listOf(3f)))
        h.dispatch(MetocheEvent.Align)
        assertEquals(3f, h.state.firstOffset, 1e-6f)
        assertEquals(3f, h.state.lastOffset, 1e-6f)
        assertEquals(3f, h.state.correctionPx, 1e-6f)
        assertEquals(1, h.state.upperCount)
    }
    @Test
    fun `align before layers is rejected and stays empty`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.Align)
        assertEquals(MetocheStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }
    @Test
    fun `reset keeps accumulated stats and empty snapshot baseline`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetUpper(listOf(0f)))
        h.dispatch(MetocheEvent.SetLower(listOf(1f)))
        h.dispatch(MetocheEvent.Align)
        h.dispatch(MetocheEvent.Reset)
        assertEquals(MetocheStage.Empty, h.stage)
        assertEquals(0, h.state.upperCount)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(ShelfmetocheStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：容差等于下限 0px 不钳制，不计 clamped。
    @Test
    fun `tolerance equal lower bound clamps neither`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(0f))
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：容差等于上限 400px 不钳制，不计 clamped。
    @Test
    fun `tolerance equal upper bound clamps neither`() {
        val h = ShelfmetocheHost()
        h.dispatch(MetocheEvent.SetTolerance(400f))
        assertEquals(0, h.stats.clampedCount)
    }
}
