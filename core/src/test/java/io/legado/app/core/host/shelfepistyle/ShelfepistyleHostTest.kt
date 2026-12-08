package io.legado.app.core.host.shelfepistyle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱顶楣单测：正例（柱数柱径楣高齐备落 Ready、承重比折算）/ 边界（超载闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设柱先报柱径 / 楣高、空态拒入）三类齐，断言均为具体值。
 */
class ShelfepistyleHostTest {

    private fun host() = ShelfepistyleHost()

    @Test
    fun `columns diameter architrave settle ready with ratio`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(300))
        assertEquals(ShelfepistyleStage.Ready, h.stage)
        assertEquals(6, h.state.spec.columns)
        assertEquals(600, h.state.spec.columnDiaMm)
        assertEquals(300, h.state.spec.architraveMm)
        assertEquals(0.416667f, h.state.loadRatio, 1e-5f)
        assertFalse(h.state.overloaded)
    }

    @Test
    fun `low ratio stays below overload gate`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(10))
        h.dispatch(ShelfepistyleEvent.SetDiameter(1200))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(150))
        assertEquals(ShelfepistyleStage.Ready, h.stage)
        assertFalse(h.state.overloaded)
        assertTrue(h.state.loadRatio < 1.4f)
    }

    @Test
    fun `ratio above gate settles overloaded degraded`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(2))
        h.dispatch(ShelfepistyleEvent.SetDiameter(200))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(1200))
        assertEquals(ShelfepistyleStage.Degraded, h.stage)
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        assertEquals(2f, h.state.loadRatio, 1e-5f)
    }

    @Test
    fun `exact gate ratio one point four is not overloaded`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(4))
        h.dispatch(ShelfepistyleEvent.SetDiameter(500))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(840))
        assertEquals(ShelfepistyleStage.Ready, h.stage)
        assertFalse(h.state.overloaded)
        assertEquals(0, h.stats.overloadedCount)
        assertEquals(1.4f, h.state.loadRatio, 1e-5f)
    }

    @Test
    fun `columns below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(1))
        assertEquals(ShelfepistyleStage.Degraded, h.stage)
        assertEquals(2, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `columns above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(21))
        assertEquals(20, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `diameter below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(100))
        assertEquals(200, h.state.spec.columnDiaMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `diameter above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(2000))
        assertEquals(1500, h.state.spec.columnDiaMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `architrave below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(0))
        assertEquals(150, h.state.spec.architraveMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `architrave above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(1500))
        assertEquals(1200, h.state.spec.architraveMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `diameter before columns is rejected and stays empty`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        assertEquals(ShelfepistyleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfepistyleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `architrave before diameter is rejected`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(300))
        // 柱数已设（columnsKnown=true），楣高被拒不回退空态：reject() 不刷新 stage（主件 ShelfepistyleHost.kt:282-286），按判据⑦ stage 保持 Ready。
        assertEquals(ShelfepistyleStage.Ready, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfepistyleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `same parameters repeat is idempotent`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(300))
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
        assertEquals(0.416667f, h.state.loadRatio, 1e-5f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(300))
        h.dispatch(ShelfepistyleEvent.Reset)
        assertEquals(ShelfepistyleStage.Empty, h.stage)
        assertEquals(2, h.state.spec.columns)
        assertEquals(200, h.state.spec.columnDiaMm)
        assertEquals(150, h.state.spec.architraveMm)
        assertEquals(0f, h.state.loadRatio, 1e-5f)
        assertFalse(h.state.overloaded)
    }

    @Test
    fun `fresh host starts empty with zero ratio`() {
        val h = host()
        assertEquals(ShelfepistyleStage.Empty, h.stage)
        assertEquals(0f, h.state.loadRatio, 1e-5f)
        assertFalse(h.state.overloaded)
        assertNull(h.reason)
    }

    @Test
    fun `stats snapshot records event and success counters`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.stats.snapshot().containsKey("eventTotal"))
        assertTrue(h.stats.snapshot().containsKey("clampedCount"))
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(1))
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        assertEquals(ShelfepistyleStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    // 主路径：柱数等于下限 2 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `columns equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(2))
        assertEquals(2, h.state.spec.columns)
        assertEquals(ShelfepistyleMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：楣高等于上限 1200mm 不钳制，不计 clamped。
    @Test
    fun `architrave equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(6))
        h.dispatch(ShelfepistyleEvent.SetDiameter(600))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(1200))
        assertEquals(1200, h.state.spec.architraveMm)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated column or diameter event does not re-count overload`() {
        val h = host()
        h.dispatch(ShelfepistyleEvent.SetColumns(2))
        h.dispatch(ShelfepistyleEvent.SetDiameter(200))
        h.dispatch(ShelfepistyleEvent.SetArchitrave(1200))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        h.dispatch(ShelfepistyleEvent.SetDiameter(210))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
        h.dispatch(ShelfepistyleEvent.SetColumns(3))
        assertTrue(h.state.overloaded)
        assertEquals(1, h.stats.overloadedCount)
    }
}
