package io.legado.app.core.host.shelfcatillus

import io.legado.app.core.host.shelfcatillus.CatillusEvent
import io.legado.app.core.host.shelfcatillus.ShelfcatillusHost
import io.legado.app.core.host.shelfcatillus.ShelfcatillusMark
import io.legado.app.core.host.shelfcatillus.ShelfcatillusStage
import io.legado.app.core.host.shelfcatillus.ShelfcatillusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滚轴状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcatillusHostTest {

    @Test
    fun `fresh host starts empty with zero smoothness and not jamming`() {
        val h = ShelfcatillusHost()
        assertEquals(ShelfcatillusStage.Empty, h.stage)
        assertEquals(0f, h.state.smoothness, 1e-6f)
        assertFalse(h.state.jamming)
    }

    @Test
    fun `set dia lands ready with configured dia`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(40))
        assertEquals(ShelfcatillusStage.Ready, h.stage)
        assertEquals(40, h.state.spec.rollerDiaMm)
    }

    @Test
    fun `full dia and full axle computes full smoothness`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(80))
        h.dispatch(CatillusEvent.SetAxle(20))
        assertEquals(1f, h.state.smoothness, 1e-6f)
        assertEquals(ShelfcatillusStage.Ready, h.stage)
    }

    @Test
    fun `min dia and min axle computes eleven point five hundredths`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(10))
        h.dispatch(CatillusEvent.SetAxle(2))
        assertEquals(0.115f, h.state.smoothness, 1e-3f)
    }

    @Test
    fun `mid dia and mid axle computes half smoothness`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(40))
        h.dispatch(CatillusEvent.SetAxle(10))
        assertEquals(0.5f, h.state.smoothness, 1e-6f)
    }

    @Test
    fun `thin axle against twenty dia marks jamming`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(20))
        h.dispatch(CatillusEvent.SetAxle(1))
        assertTrue(h.state.jamming)
        assertEquals(1, h.stats.jammingCount)
        assertEquals(ShelfcatillusStage.Degraded, h.stage)
        assertEquals(ShelfcatillusMark.JAMMING, h.lastMark)
    }

    @Test
    fun `axle four against twenty dia stays not jamming at gate`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(20))
        h.dispatch(CatillusEvent.SetAxle(4))
        assertFalse(h.state.jamming)
        assertEquals(0, h.stats.jammingCount)
    }

    @Test
    fun `dia below ten and above eighty both clamp`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(-5))
        assertEquals(10, h.state.spec.rollerDiaMm)
        h.dispatch(CatillusEvent.SetDia(99))
        assertEquals(80, h.state.spec.rollerDiaMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfcatillusStage.Degraded, h.stage)
    }

    @Test
    fun `axle below two and above twenty both clamp`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(40))
        h.dispatch(CatillusEvent.SetAxle(0))
        assertEquals(2, h.state.spec.axleMm)
        h.dispatch(CatillusEvent.SetAxle(30))
        assertEquals(20, h.state.spec.axleMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `axle before dia is rejected and stays empty`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetAxle(10))
        assertEquals(ShelfcatillusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcatillusMark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeated same dia is idempotent and unchanged`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(40))
        val before = h.state.smoothness
        h.dispatch(CatillusEvent.SetDia(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfcatillusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.smoothness, 1e-6f)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `repeated same axle is idempotent`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(40))
        h.dispatch(CatillusEvent.SetAxle(10))
        h.dispatch(CatillusEvent.SetAxle(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(10, h.state.spec.axleMm)
    }

    @Test
    fun `jamming flips off when axle raised above gate`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(20))
        h.dispatch(CatillusEvent.SetAxle(1))
        assertTrue(h.state.jamming)
        h.dispatch(CatillusEvent.SetAxle(4))
        assertFalse(h.state.jamming)
        assertEquals(1, h.stats.jammingCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(-5))
        h.dispatch(CatillusEvent.SetAxle(30))
        h.dispatch(CatillusEvent.Reset)
        assertEquals(ShelfcatillusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.rollerDiaMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(-5))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfcatillusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：轮径等于下限 10mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `dia equal lower bound clamps neither`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(10))
        assertEquals(10, h.state.spec.rollerDiaMm)
        assertEquals(ShelfcatillusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：轴径等于上限 20mm 不钳制，不计 clamped。
    @Test
    fun `axle equal upper bound clamps neither`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(40))
        h.dispatch(CatillusEvent.SetAxle(20))
        assertEquals(20, h.state.spec.axleMm)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated dia event does not re-count jamming`() {
        val h = ShelfcatillusHost()
        h.dispatch(CatillusEvent.SetDia(20))
        h.dispatch(CatillusEvent.SetAxle(1))
        assertTrue(h.state.jamming)
        assertEquals(1, h.stats.jammingCount)
        h.dispatch(CatillusEvent.SetDia(15))
        assertTrue(h.state.jamming)
        assertEquals(1, h.stats.jammingCount)
    }
}
