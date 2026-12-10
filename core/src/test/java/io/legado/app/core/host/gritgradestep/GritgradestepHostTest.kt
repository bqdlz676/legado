package io.legado.app.core.host.gritgradestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨刃分阶包测试（gritgradestep）。
 * 覆盖：五阶落档、四条边界值归属（闭区间归较粗一阶）、非法与脏值、
 * 阶序列推进、缺阶识别、计数汇总与连续性判定。
 */
class GritgradestepHostTest {

    // 去皮档：50 目低于去皮分界 60。
    @Test
    fun `低目数落去皮档`() {
        assertEquals(StepTier.PEEL, GritgradestepHost.classify(50.0).tier)
    }

    // 粗磨档：100 目落在 [60, 220]。
    @Test
    fun `中低目数落粗磨档`() {
        assertEquals(StepTier.COARSE, GritgradestepHost.classify(100.0).tier)
    }

    // 中磨档：400 目落在 (220, 600]。
    @Test
    fun `中目数落中磨档`() {
        assertEquals(StepTier.MEDIUM, GritgradestepHost.classify(400.0).tier)
    }

    // 细磨档：1000 目落在 (600, 1500]。
    @Test
    fun `高目中落细磨档`() {
        assertEquals(StepTier.FINE, GritgradestepHost.classify(1000.0).tier)
    }

    // 荡刀档：2000 目落在 (1500, 3000]。
    @Test
    fun `高目数落荡刀档`() {
        assertEquals(StepTier.STROP, GritgradestepHost.classify(2000.0).tier)
    }

    // 边界 220 归粗磨（较粗一阶），不归中磨。
    @Test
    fun `边界220归粗磨`() {
        val r = GritgradestepHost.classify(220.0)
        assertEquals(StepTier.COARSE, r.tier)
        assertTrue(r.boundaryHit)
    }

    // 边界 600 归中磨，不归细磨。
    @Test
    fun `边界600归中磨`() {
        val r = GritgradestepHost.classify(600.0)
        assertEquals(StepTier.MEDIUM, r.tier)
        assertTrue(r.boundaryHit)
    }

    // 边界 1500 归细磨，不归荡刀。
    @Test
    fun `边界1500归细磨`() {
        val r = GritgradestepHost.classify(1500.0)
        assertEquals(StepTier.FINE, r.tier)
        assertTrue(r.boundaryHit)
    }

    // 边界 3000 归荡刀。
    @Test
    fun `边界3000归荡刀`() {
        val r = GritgradestepHost.classify(3000.0)
        assertEquals(StepTier.STROP, r.tier)
        assertTrue(r.boundaryHit)
    }

    // 低于合法下限 40：落无效档，不抛异常。
    @Test
    fun `低于下限落无效档`() {
        assertEquals(StepTier.INVALID, GritgradestepHost.classify(20.0).tier)
    }

    // 高于合法上限 5000：落无效档。
    @Test
    fun `高于上限落无效档`() {
        assertEquals(StepTier.INVALID, GritgradestepHost.classify(8000.0).tier)
    }

    // NaN：脏值落无效档。
    @Test
    fun `NaN落无效档`() {
        assertEquals(StepTier.INVALID, GritgradestepHost.classify(Double.NaN).tier)
    }

    // 3001 目：超出荡刀上界但未超法定上限，仍落无效档。
    @Test
    fun `超出荡刀上界落无效档`() {
        assertEquals(StepTier.INVALID, GritgradestepHost.classify(3001.0).tier)
    }

    // 阶序推进：粗磨的下一阶是中磨；荡刀之后无下一阶。
    @Test
    fun `取下一阶阶序连续`() {
        assertEquals(StepTier.MEDIUM, GritgradestepHost.nextTier(StepTier.COARSE))
        assertEquals(null, GritgradestepHost.nextTier(StepTier.STROP))
    }

    // 序列展开：粗磨到荡刀应连续覆盖四档。
    @Test
    fun `粗到细序列覆盖标准链`() {
        val seq = GritgradestepHost.sequenceRequired(StepTier.COARSE, StepTier.STROP)
        assertEquals(
            listOf(StepTier.COARSE, StepTier.MEDIUM, StepTier.FINE, StepTier.STROP),
            seq
        )
    }

    // 反向序列：由细到粗返回空表，不自动倒序。
    @Test
    fun `反向递进返回空序列`() {
        assertTrue(
            GritgradestepHost.sequenceRequired(StepTier.STROP, StepTier.COARSE).isEmpty()
        )
    }

    // 缺阶识别：跳过中磨时，缺阶清单含中磨。
    @Test
    fun `缺阶清单标出跳过的档位`() {
        val missing = GritgradestepHost.missingStages(
            listOf(StepTier.COARSE, StepTier.FINE, StepTier.STROP)
        )
        assertEquals(listOf(StepTier.MEDIUM), missing)
    }

    // 计数汇总：六档齐全，总数与各档计数相符。
    @Test
    fun `计数表覆盖全部档位`() {
        val results = listOf(
            GritgradestepHost.classify(100.0),
            GritgradestepHost.classify(400.0),
            GritgradestepHost.classify(400.0),
            GritgradestepHost.classify(8000.0)
        )
        val tally = GritgradestepStats.tally(results)
        assertEquals(4, tally.total)
        assertEquals(1, GritgradestepStats.countOf(results, StepTier.COARSE))
        assertEquals(2, GritgradestepStats.countOf(results, StepTier.MEDIUM))
        assertEquals(1, GritgradestepStats.invalidCount(results))
    }

    // 连续性：相邻 order 差 1 为连续；跳阶判不连续。
    @Test
    fun `阶序连续性判定`() {
        val continuous = listOf(StepTier.COARSE, StepTier.MEDIUM, StepTier.FINE)
        assertTrue(GritgradestepHost.isContinuous(continuous))
        val jump = listOf(StepTier.COARSE, StepTier.FINE)
        assertFalse(GritgradestepHost.isContinuous(jump))
    }

    // 链覆盖度：走过三档时覆盖度为 0.75；空表回 0。
    @Test
    fun `标准链覆盖度按比例计算`() {
        val results = listOf(
            GritgradestepHost.classify(100.0),
            GritgradestepHost.classify(400.0),
            GritgradestepHost.classify(1000.0)
        )
        assertEquals(0.75, GritgradestepStats.chainCoverage(results), 1e-9)
        assertEquals(0.0, GritgradestepStats.chainCoverage(emptyList()), 1e-9)
    }

    // 对账 · 标准链累计去料量为四阶单次 allowance 之和。
    @Test
    fun `standard chain total allowance sums`() {
        val total = GritgradestepHost.totalAllowance(GritgradestepHost.standardChain())
        assertEquals(0.122, total, 1e-9)
    }

    // 边界 · 有效两档阶差取 order 绝对值；任一无效回 -1。
    @Test
    fun `order gap absolute or minus one on invalid`() {
        assertEquals(3, GritgradestepHost.orderGap(StepTier.COARSE, StepTier.STROP))
        assertEquals(-1, GritgradestepHost.orderGap(StepTier.COARSE, StepTier.INVALID))
    }
}
