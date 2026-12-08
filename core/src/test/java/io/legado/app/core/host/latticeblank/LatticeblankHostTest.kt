package io.legado.app.core.host.latticeblank

import io.legado.app.core.host.latticeblank.BlankEvent
import io.legado.app.core.host.latticeblank.BlankStage
import io.legado.app.core.host.latticeblank.BlankVerdict
import io.legado.app.core.host.latticeblank.LatticeblankHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态收口单测：正例（三项齐全落 Ready）/ 边界（单项空态文案键与建议、多项复合）/
 * 非法（装载失败、复位）三类齐，断言均为具体值。
 */
class LatticeblankHostTest {

    private fun host() = LatticeblankHost()

    @Test
    fun `all valid settles ready`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 200, 300, 5, 4000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankVerdict.PLAIN, h.lastMark)
        assertEquals("", h.state.key)
        assertEquals(0, h.state.hitCount)
        assertEquals("排版有效，可落版压印", h.state.suggestion)
        assertEquals(4000L, h.state.nowMs)
    }

    @Test
    fun `edge zero single blank`() {
        val h = host()
        h.dispatch(BlankEvent.Check(0, 200, 300, 5, 4001L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankVerdict.BLANK, h.lastMark)
        assertEquals("lattice.blank.edge_zero", h.state.key)
        assertEquals("菱边需大于 0，请调整压印单元尺寸", h.state.suggestion)
        assertEquals(1, h.state.hitCount)
    }

    @Test
    fun `zero width frame invalid`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 0, 300, 5, 4002L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("lattice.blank.frame_invalid", h.state.key)
        assertEquals("版心宽高需为正数，请核对页面尺寸", h.state.suggestion)
    }

    @Test
    fun `negative height frame invalid`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 200, -3, 5, 4003L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("lattice.blank.frame_invalid", h.state.key)
        assertEquals(1, h.state.hitCount)
    }

    @Test
    fun `negative width frame invalid`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, -8, 300, 5, 4004L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("lattice.blank.frame_invalid", h.state.key)
    }

    @Test
    fun `depth zero single blank`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 200, 300, 0, 4005L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("lattice.blank.depth_zero", h.state.key)
        assertEquals("压深需大于 0，请补充压印深度", h.state.suggestion)
    }

    @Test
    fun `edge and depth compound`() {
        val h = host()
        h.dispatch(BlankEvent.Check(0, 200, 300, 0, 4006L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankVerdict.COMPOUND, h.lastMark)
        assertEquals("lattice.blank.compound", h.state.key)
        assertEquals("多项空态并存，请逐项补齐菱边、版心与压深", h.state.suggestion)
        assertEquals(2, h.state.hitCount)
    }

    @Test
    fun `edge and frame compound`() {
        val h = host()
        h.dispatch(BlankEvent.Check(0, 0, 300, 5, 4007L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(2, h.state.hitCount)
        assertEquals("lattice.blank.compound", h.state.key)
    }

    @Test
    fun `frame and depth compound`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 200, 0, 0, 4008L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(2, h.state.hitCount)
    }

    @Test
    fun `all three compound hit count three`() {
        val h = host()
        h.dispatch(BlankEvent.Check(0, 0, -1, 0, 4009L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(3, h.state.hitCount)
        assertEquals("lattice.blank.compound", h.state.key)
    }

    @Test
    fun `fault event carries reason`() {
        val h = host()
        h.dispatch(BlankEvent.Fault("blank sheet not loaded", 4010L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankVerdict.INVALID, h.lastMark)
        assertEquals("blank sheet not loaded", h.reason)
    }

    @Test
    fun `reset returns ready`() {
        val h = host()
        h.dispatch(BlankEvent.Check(0, 200, 300, 0, 4011L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals("", h.state.key)
        assertEquals(0, h.state.hitCount)
    }

    @Test
    fun `minimal valid values ready`() {
        val h = host()
        h.dispatch(BlankEvent.Check(1, 1, 1, 1, 4012L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals("", h.state.key)
    }

    @Test
    fun `frame invalid both dimensions zero`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 0, 0, 5, 4013L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("lattice.blank.frame_invalid", h.state.key)
        assertEquals(1, h.state.hitCount)
    }

    @Test
    fun `stats record ready blank compound counts`() {
        val h = host()
        h.dispatch(BlankEvent.Check(10, 200, 300, 5, 4014L))
        h.dispatch(BlankEvent.Check(0, 200, 300, 5, 4015L))
        h.dispatch(BlankEvent.Check(0, 0, 300, 0, 4016L))
        assertEquals(3, h.stats.checkCount)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.blankCount)
        assertEquals(1, h.stats.compoundCount)
        assertTrue(h.stats.snapshot().containsKey("compoundCount"))
    }
}
