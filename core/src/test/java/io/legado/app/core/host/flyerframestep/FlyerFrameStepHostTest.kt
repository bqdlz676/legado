package io.legado.app.core.host.flyerframestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * flyerframestep 牵伸分阶单测（JUnit4）。
 * 重点锁定边界值归属：四条边界一律归低阶，紧邻上侧才升入高阶。
 */
class FlyerFrameStepHostTest {

    private val host = FlyerFrameStepHost()
    private val stats = FlyerFrameStepStats()

    @Test
    fun `络筒区间归入络筒阶段`() {
        val model = host.classify(1.05)
        assertEquals(DraftStage.WINDING, model.stage)
        assertTrue(model.isValid)
    }

    @Test
    fun `细纱区间归入细纱阶段`() {
        val model = host.classify(30.0)
        assertEquals(DraftStage.SPINNING, model.stage)
    }

    @Test
    fun `边界1点2归低阶络筒`() {
        val model = host.classify(DraftStepConst.BOUND_LOW)
        assertEquals(DraftStage.WINDING, model.stage)
        assertTrue(model.onBoundary)
    }

    @Test
    fun `边界3点0归低阶梳棉`() {
        val model = host.classify(DraftStepConst.BOUND_MID1)
        assertEquals(DraftStage.CARDING, model.stage)
        assertTrue(model.onBoundary)
    }

    @Test
    fun `边界6点0归低阶制条`() {
        val model = host.classify(DraftStepConst.BOUND_MID2)
        assertEquals(DraftStage.DRAWING, model.stage)
        assertTrue(model.onBoundary)
    }

    @Test
    fun `边界12点0归低阶粗纱`() {
        val model = host.classify(DraftStepConst.BOUND_MID3)
        assertEquals(DraftStage.ROVING, model.stage)
        assertTrue(model.onBoundary)
    }

    @Test
    fun `边界紧邻上侧才升入梳棉`() {
        val model = host.classify(1.2001)
        assertEquals(DraftStage.CARDING, model.stage)
        assertFalse(model.onBoundary)
    }

    @Test
    fun `下限1点0归入络筒`() {
        val model = host.classify(1.0)
        assertEquals(DraftStage.WINDING, model.stage)
    }

    @Test
    fun `上限60点0归入细纱`() {
        val model = host.classify(DraftStepConst.RATIO_MAX)
        assertEquals(DraftStage.SPINNING, model.stage)
    }

    @Test
    fun `零牵伸返回 E_RANGE`() {
        val model = host.classify(0.0)
        assertEquals(DraftStepModel.CODE_RANGE, model.errorCode)
        assertNull(model.stage)
    }

    @Test
    fun `负牵伸返回 E_RANGE`() {
        val model = host.classify(-4.0)
        assertEquals(DraftStepModel.CODE_RANGE, model.errorCode)
    }

    @Test
    fun `小于1点0的无牵伸返回 E_RANGE`() {
        val model = host.classify(0.5)
        assertEquals(DraftStepModel.CODE_RANGE, model.errorCode)
    }

    @Test
    fun `超上限牵伸返回 E_OVER`() {
        val model = host.classify(80.0)
        assertEquals(DraftStepModel.CODE_OVER, model.errorCode)
    }

    @Test
    fun `NaN 牵伸返回 E_NAN`() {
        val model = host.classify(Double.NaN)
        assertEquals(DraftStepModel.CODE_NAN, model.errorCode)
        assertNull(model.stage)
    }

    @Test
    fun `无穷大牵伸返回 E_NAN`() {
        val model = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(DraftStepModel.CODE_NAN, model.errorCode)
    }

    @Test
    fun `同一倍数重复判定结果幂等`() {
        val first = host.classify(7.5)
        val second = host.classify(7.5)
        assertEquals(first.stage, second.stage)
        assertEquals(first.onBoundary, second.onBoundary)
    }

    @Test
    fun `空批汇总有效数为零且顶级排名归零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.validCount)
        assertEquals(0, summary.topStageRank)
        assertEquals(0, summary.boundaryHitCount)
    }

    @Test
    fun `阶段计数与临界命中分别累加`() {
        val models = host.classifyAll(listOf(1.0, 1.2, 3.0, 7.5, 30.0))
        val summary = stats.summarize(models)
        assertEquals(5, summary.totalCount)
        assertEquals(2, summary.stageCounts[DraftStage.WINDING])
        assertEquals(2, summary.boundaryHitCount)
        assertEquals(DraftStage.SPINNING.rank, summary.topStageRank)
    }

    @Test
    fun `边界命中清单只含有效临界条目`() {
        val models = host.classifyAll(listOf(1.2, 3.0, 9.9, Double.NaN))
        val hits = stats.boundaryHits(models)
        assertEquals(2, hits.size)
    }

    @Test
    fun `按阶段计数与空阶段兜底`() {
        val models = host.classifyAll(listOf(1.05, 2.0, 5.0))
        assertEquals(1, stats.countByStage(models, DraftStage.WINDING))
        assertEquals(0, stats.countByStage(models, null))
    }
}
