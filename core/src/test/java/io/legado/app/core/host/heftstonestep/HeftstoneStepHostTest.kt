package io.legado.app.core.host.heftstonestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨石分阶纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属、统计计数。
 */
class HeftstoneStepHostTest {

    private fun host() = HeftstoneStepHost()

    @Test
    fun `rough blank falls to select stone`() {
        val r = host().evaluate(100.0)
        assertTrue(r.resolved)
        assertEquals(HeftstoneStage.SELECT_STONE, r.stage)
        assertEquals(1, r.stageOrder)
    }

    @Test
    fun `cut surface falls to rough cut`() {
        val r = host().evaluate(50.0)
        assertEquals(HeftstoneStage.ROUGH_CUT, r.stage)
        assertEquals(2, r.stageOrder)
    }

    @Test
    fun `coarse grind surface falls to coarse grind`() {
        val r = host().evaluate(20.0)
        assertEquals(HeftstoneStage.COARSE_GRIND, r.stage)
        assertEquals(3, r.stageOrder)
    }

    @Test
    fun `fine grind surface falls to fine grind`() {
        val r = host().evaluate(10.0)
        assertEquals(HeftstoneStage.FINE_GRIND, r.stage)
        assertEquals(4, r.stageOrder)
    }

    @Test
    fun `mirror surface falls to polish`() {
        val r = host().evaluate(3.0)
        assertEquals(HeftstoneStage.POLISH, r.stage)
        assertEquals(5, r.stageOrder)
    }

    @Test
    fun `boundary eighty belongs to select stone`() {
        // 边界 80 归粗侧选石：临界件不提前晋级到开料。
        assertEquals(HeftstoneStage.SELECT_STONE, HeftstoneStepModel.stageOf(80.0))
    }

    @Test
    fun `boundary forty belongs to rough cut`() {
        assertEquals(HeftstoneStage.ROUGH_CUT, HeftstoneStepModel.stageOf(40.0))
    }

    @Test
    fun `boundary sixteen belongs to coarse grind`() {
        assertEquals(HeftstoneStage.COARSE_GRIND, HeftstoneStepModel.stageOf(16.0))
    }

    @Test
    fun `boundary six belongs to fine grind`() {
        assertEquals(HeftstoneStage.FINE_GRIND, HeftstoneStepModel.stageOf(6.0))
    }

    @Test
    fun `nan returns nan input`() {
        val r = host().evaluate(Double.NaN)
        assertEquals(HeftstoneStepReason.NAN_INPUT, r.reason)
        assertFalse(r.resolved)
    }

    @Test
    fun `negative roughness returns negative ra`() {
        val r = host().evaluate(-2.0)
        assertEquals(HeftstoneStepReason.NEGATIVE_RA, r.reason)
    }

    @Test
    fun `over range returns range invalid`() {
        val r = host().evaluate(500.1)
        assertEquals(HeftstoneStepReason.RANGE_INVALID, r.reason)
    }

    @Test
    fun `next stage advances and polish stays at polish`() {
        assertEquals(HeftstoneStage.ROUGH_CUT, HeftstoneStepModel.nextOf(HeftstoneStage.SELECT_STONE))
        assertEquals(HeftstoneStage.POLISH, HeftstoneStepModel.nextOf(HeftstoneStage.POLISH))
    }

    @Test
    fun `repeated evaluate is idempotent and counts twice`() {
        val h = host()
        val first = h.evaluate(20.0)
        val second = h.evaluate(20.0)
        assertEquals(first, second)
        assertEquals(2, h.stats().eventTotal)
        assertEquals(2, h.stats().readyCount)
    }

    @Test
    fun `fresh host starts from empty state and zero stats`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(HeftstoneStepStats.Empty, h.stats())
    }

    @Test
    fun `polish is final stage and select is rough stage`() {
        val polish = host().evaluate(3.0)
        assertTrue(polish.isFinal)
        assertFalse(polish.roughStage)
        val select = host().evaluate(100.0)
        assertFalse(select.isFinal)
        assertTrue(select.roughStage)
    }

    @Test
    fun `stats split stages and invalid reasons`() {
        val h = host()
        h.evaluate(100.0)
        h.evaluate(3.0)
        h.evaluate(-1.0)
        val s = h.stats()
        assertEquals(3, s.eventTotal)
        assertEquals(2, s.readyCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.selectCount)
        assertEquals(1, s.polishCount)
        assertEquals(1, s.negativeCount)
    }

    // 边界 · 擦线 80 达晋级门槛；末道抛光不晋级、进度满档、缺口记零。
    @Test
    fun `ready at boundary and polish final closes gap`() {
        val edge = host().evaluate(80.0)
        assertEquals(0.0, edge.gapUm, 1e-9)
        assertTrue(edge.readyForNext)
        val polish = host().evaluate(3.0)
        assertFalse(polish.readyForNext)
        assertTrue(polish.isFinal)
        assertEquals(0.0, polish.gapUm, 1e-9)
        assertEquals(1.0, polish.progressRatio, 1e-9)
    }

    // 对账 · 五道工序落档合计等于成立条数；末道与粗段计数回查。
    @Test
    fun `staged count equals ready count and stage buckets`() {
        val h = host()
        h.evaluate(100.0)
        h.evaluate(3.0)
        val s = h.stats()
        assertEquals(2, s.stagedCount())
        assertEquals(s.readyCount, s.stagedCount())
        assertEquals(1, s.finalCount)
        assertEquals(1, s.roughCount)
        // ra=100 距 SELECT_STONE 边界 +20 未晋级；POLISH 恒不晋级（Model.kt:153-154）→ 0
        assertEquals(0, s.readyForNextCount)
    }
}
