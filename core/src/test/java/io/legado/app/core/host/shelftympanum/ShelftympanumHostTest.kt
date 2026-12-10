package io.legado.app.core.host.shelftympanum

import io.legado.app.core.host.shelftympanum.ShelftympanumHost
import io.legado.app.core.host.shelftympanum.ShelftympanumStats
import io.legado.app.core.host.shelftympanum.TympanumEvent
import io.legado.app.core.host.shelftympanum.TympanumMark
import io.legado.app.core.host.shelftympanum.TympanumStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 三角区占位状态机单测：断言均为具体值——改坏行为即变红。 */
class ShelftympanumHostTest {
    @Test
    fun `fresh host starts empty with zero top count`() {
        val h = ShelftympanumHost()
        assertEquals(TympanumStage.Empty, h.stage)
        assertEquals(0, h.state.topCount)
        assertFalse(h.state.safe)
    }
    @Test
    fun `three tapered rows count three four five`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.SetRows(3))
        h.dispatch(TympanumEvent.SetStep(1))
        h.dispatch(TympanumEvent.Shape)
        assertEquals(listOf(3, 4, 5), h.state.rowCounts)
        assertEquals(12, h.state.totalSlots)
        assertEquals(3, h.state.topCount)
        assertTrue(h.state.safe)
        assertEquals(TympanumStage.Ready, h.stage)
    }
    @Test
    fun `zero step keeps every row at base count`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.SetRows(3))
        h.dispatch(TympanumEvent.SetStep(0))
        h.dispatch(TympanumEvent.Shape)
        assertEquals(listOf(5, 5, 5), h.state.rowCounts)
        assertEquals(15, h.state.totalSlots)
    }
    @Test
    fun `steep taper clips top row to zero and marks unsafe`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(3))
        h.dispatch(TympanumEvent.SetRows(3))
        h.dispatch(TympanumEvent.SetStep(2))
        h.dispatch(TympanumEvent.Shape)
        assertEquals(listOf(0, 1, 3), h.state.rowCounts)
        assertEquals(0, h.state.topCount)
        assertFalse(h.state.safe)
        assertEquals(TympanumStage.Degraded, h.stage)
    }
    @Test
    fun `base above sixty four clamps to sixty four`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(100))
        assertEquals(64, h.state.rowCounts.first())
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TympanumMark.CLAMPED, h.lastMark)
    }
    @Test
    fun `rows above twelve clamp to twelve`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.SetRows(20))
        assertEquals(12, h.state.rowCounts.size)
        assertEquals(1, h.stats.clampedCount)
    }
    @Test
    fun `step above eight clamps to eight`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.SetStep(20))
        assertEquals(1, h.stats.clampedCount)
    }
    @Test
    fun `negative base clamps to one`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(-4))
        assertEquals(1, h.state.rowCounts.first())
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TympanumStage.Degraded, h.stage)
    }
    @Test
    fun `probe in range returns count and out of range is rejected`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.SetRows(3))
        h.dispatch(TympanumEvent.SetStep(1))
        h.dispatch(TympanumEvent.ProbeRow(0))
        assertEquals(3, h.state.rowCounts[0])
        h.dispatch(TympanumEvent.ProbeRow(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TympanumMark.REJECTED, h.lastMark)
    }
    @Test
    fun `shape before base is rejected and stays empty`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.Shape)
        assertEquals(TympanumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }
    @Test
    fun `reset keeps accumulated stats and empty snapshot baseline`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.Shape)
        h.dispatch(TympanumEvent.Reset)
        assertEquals(TympanumStage.Empty, h.stage)
        assertEquals(0, h.state.topCount)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(ShelftympanumStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：底行条数等于下限 1 不钳制，回读顶端条数，不计 clamped。
    @Test
    fun `base equal lower bound clamps neither`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(1))
        assertEquals(1, h.state.topCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：行数等于上限 12 不钳制，回读行数，不计 clamped。
    @Test
    fun `rows equal upper bound clamps neither`() {
        val h = ShelftympanumHost()
        h.dispatch(TympanumEvent.SetBase(5))
        h.dispatch(TympanumEvent.SetRows(12))
        assertEquals(12, h.state.rowCounts.size)
        assertEquals(0, h.stats.clampedCount)
    }
}
