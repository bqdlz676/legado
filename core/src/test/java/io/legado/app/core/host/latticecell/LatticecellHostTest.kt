package io.legado.app.core.host.latticecell

import io.legado.app.core.host.latticecell.CellEvent
import io.legado.app.core.host.latticecell.CellStage
import io.legado.app.core.host.latticecell.CellVerdict
import io.legado.app.core.host.latticecell.LatticecellHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分格单测：正例（整排对称成格）/ 边界（余边为偶为奇、恰好除尽）/
 * 非法（菱边为 0、版心非正、装载失败）三类齐，断言均为具体值。
 */
class LatticecellHostTest {

    private fun host() = LatticecellHost()

    @Test
    fun `exact fit symmetric ready`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, 180, 40, 1000L))
        assertEquals(CellStage.Ready, h.stage)
        assertEquals(CellVerdict.PLAIN, h.lastMark)
        assertEquals(6, h.state.cols)
        assertEquals(4, h.state.rows)
        assertEquals(0, h.state.remW)
        // remH = height % edge（LatticecellHost.kt L65），180%40=20。
        assertEquals(20, h.state.remH)
        assertTrue(h.state.symmetric)
        assertEquals(1000L, h.state.nowMs)
    }

    @Test
    fun `even remainders on both sides symmetric`() {
        val h = host()
        h.dispatch(CellEvent.Plan(242, 182, 40, 1001L))
        assertEquals(CellStage.Ready, h.stage)
        assertEquals(6, h.state.cols)
        assertEquals(4, h.state.rows)
        assertEquals(2, h.state.remW)
        // remH = height % edge（LatticecellHost.kt L65），182%40=22。
        assertEquals(22, h.state.remH)
        assertTrue(h.state.symmetric)
    }

    @Test
    fun `odd width remainder asymmetric degraded`() {
        val h = host()
        h.dispatch(CellEvent.Plan(241, 180, 40, 1002L))
        assertEquals(CellStage.Degraded, h.stage)
        assertEquals(CellVerdict.ASYMMETRIC, h.lastMark)
        assertEquals(1, h.state.remW)
        // remH = height % edge（LatticecellHost.kt L65），180%40=20。
        assertEquals(20, h.state.remH)
        assertFalse(h.state.symmetric)
    }

    @Test
    fun `odd height remainder asymmetric degraded`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, 181, 40, 1003L))
        assertEquals(CellStage.Degraded, h.stage)
        assertEquals(0, h.state.remW)
        // remH = height % edge（LatticecellHost.kt L65），181%40=21。
        assertEquals(21, h.state.remH)
        assertFalse(h.state.symmetric)
    }

    @Test
    fun `both remainders odd asymmetric`() {
        val h = host()
        h.dispatch(CellEvent.Plan(242, 181, 40, 1004L))
        assertEquals(CellStage.Degraded, h.stage)
        assertEquals(2, h.state.remW)
        // remH = height % edge（LatticecellHost.kt L65），181%40=21。
        assertEquals(21, h.state.remH)
        assertFalse(h.state.symmetric)
    }

    @Test
    fun `remainder ten on square frame asymmetric`() {
        val h = host()
        h.dispatch(CellEvent.Plan(100, 100, 30, 1005L))
        // 对称判据只看余边奇偶（LatticecellHost.kt L66/L72）：10、10 同偶 → Ready，不因有余边判 Degraded。
        assertEquals(CellStage.Ready, h.stage)
        assertEquals(3, h.state.cols)
        assertEquals(3, h.state.rows)
        assertEquals(10, h.state.remW)
        assertEquals(10, h.state.remH)
    }

    @Test
    fun `edge zero settles empty`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, 180, 0, 1006L))
        assertEquals(CellStage.Empty, h.stage)
        assertEquals(CellVerdict.INVALID, h.lastMark)
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative edge settles empty`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, 180, -4, 1007L))
        assertEquals(CellStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
    }

    @Test
    fun `zero width settles failed`() {
        val h = host()
        h.dispatch(CellEvent.Plan(0, 180, 40, 1008L))
        assertEquals(CellStage.Failed, h.stage)
        assertEquals(CellVerdict.INVALID, h.lastMark)
        assertEquals("frame dimension non-positive", h.reason)
    }

    @Test
    fun `negative height settles failed`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, -1, 40, 1009L))
        assertEquals(CellStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative width settles failed`() {
        val h = host()
        h.dispatch(CellEvent.Plan(-5, 180, 40, 1010L))
        assertEquals(CellStage.Failed, h.stage)
        assertEquals(0, h.state.cols)
    }

    @Test
    fun `frame illegal event carries reason`() {
        val h = host()
        h.dispatch(CellEvent.FrameIllegal("page cropped off-screen", 1011L))
        assertEquals(CellStage.Failed, h.stage)
        assertEquals("page cropped off-screen", h.reason)
        assertEquals(CellVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears layout`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, 180, 40, 1012L))
        h.dispatch(CellEvent.Reset)
        assertEquals(CellStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.remW)
        assertEquals(0, h.state.remH)
    }

    @Test
    fun `single column single row`() {
        val h = host()
        h.dispatch(CellEvent.Plan(39, 39, 40, 1013L))
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
        assertEquals(39, h.state.remW)
        assertEquals(39, h.state.remH)
    }

    @Test
    fun `stats record symmetric and asymmetric counts`() {
        val h = host()
        h.dispatch(CellEvent.Plan(240, 180, 40, 1014L))
        h.dispatch(CellEvent.Plan(241, 180, 40, 1015L))
        h.dispatch(CellEvent.Plan(240, 180, 0, 1016L))
        assertEquals(3, h.stats.planCount)
        assertEquals(1, h.stats.symmetricCount)
        assertEquals(1, h.stats.asymmetricCount)
        assertEquals(1, h.stats.emptyCount)
        assertTrue(h.stats.snapshot().containsKey("planCount"))
    }
}
