package io.legado.app.core.host.lashjointstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lashjointstep 单测（JUnit4）。
 * 覆盖：五阶落位、四道边界等值归属（归低阶）、NaN/负值/无穷非法、工序推进、幂等、空态汇总。
 */
class LashJointStepHostTest {

    @Test
    fun `细竹径落入选竹阶`() {
        val r = LashJointStepHost.classify(1.0)
        assertEquals(LashJointStage.SELECT.order, r.stageCode)
    }

    @Test
    fun `边界 2 厘米等值归低阶选竹`() {
        val r = LashJointStepHost.classify(LashJointBoundary.B1)
        assertEquals(LashJointStage.SELECT.order, r.stageCode)
    }

    @Test
    fun `刚过 2 厘米落入削节阶`() {
        val r = LashJointStepHost.classify(2.01)
        assertEquals(LashJointStage.SHAVE.order, r.stageCode)
    }

    @Test
    fun `边界 4 厘米等值归低阶削节`() {
        val r = LashJointStepHost.classify(LashJointBoundary.B2)
        assertEquals(LashJointStage.SHAVE.order, r.stageCode)
    }

    @Test
    fun `中等竹径落入排铺阶`() {
        val r = LashJointStepHost.classify(5.0)
        assertEquals(LashJointStage.LAY.order, r.stageCode)
    }

    @Test
    fun `边界 6 厘米等值归低阶排铺`() {
        val r = LashJointStepHost.classify(LashJointBoundary.B3)
        assertEquals(LashJointStage.LAY.order, r.stageCode)
    }

    @Test
    fun `较粗竹径落入扎捆阶`() {
        val r = LashJointStepHost.classify(7.0)
        assertEquals(LashJointStage.BIND.order, r.stageCode)
    }

    @Test
    fun `边界 8 厘米等值归低阶扎捆`() {
        val r = LashJointStepHost.classify(LashJointBoundary.B4)
        assertEquals(LashJointStage.BIND.order, r.stageCode)
    }

    @Test
    fun `粗竹径落入下水阶`() {
        val r = LashJointStepHost.classify(9.0)
        assertEquals(LashJointStage.LAUNCH.order, r.stageCode)
    }

    @Test
    fun `竹径 NaN 返回非法兜底不抛异常`() {
        val r = LashJointStepHost.classify(Double.NaN)
        assertEquals(LashJointStepResult.CODE_NAN, r.errorCode)
        assertEquals(0, r.stageCode)
    }

    @Test
    fun `负竹径返回非法兜底`() {
        val r = LashJointStepHost.classify(-1.5)
        assertEquals(LashJointStepResult.CODE_INVALID, r.errorCode)
    }

    @Test
    fun `正无穷竹径返回非法兜底`() {
        val r = LashJointStepHost.classify(Double.POSITIVE_INFINITY)
        assertEquals(LashJointStepResult.CODE_INVALID, r.errorCode)
    }

    @Test
    fun `工序单向推进到下水后为空`() {
        assertEquals(LashJointStage.SHAVE, LashJointStepHost.nextStage(LashJointStage.SELECT))
        assertEquals(LashJointStage.LAY, LashJointStepHost.nextStage(LashJointStage.SHAVE))
        assertEquals(LashJointStage.BIND, LashJointStepHost.nextStage(LashJointStage.LAY))
        assertEquals(LashJointStage.LAUNCH, LashJointStepHost.nextStage(LashJointStage.BIND))
        assertNull(LashJointStepHost.nextStage(LashJointStage.LAUNCH))
    }

    @Test
    fun `在制判定未到下水为真下水为假`() {
        assertTrue(LashJointStepHost.inProcess(LashJointStepHost.classify(3.0)))
        assertFalse(LashJointStepHost.inProcess(LashJointStepHost.classify(9.0)))
    }

    @Test
    fun `同一竹径两次落阶结果一致满足幂等`() {
        assertEquals(LashJointStepHost.classify(5.0), LashJointStepHost.classify(5.0))
    }

    @Test
    fun `空批汇总返回归零兜底`() {
        val stats = LashJointStepStatsHost.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.overallMeanCm, 1e-9)
        assertEquals(0.0, LashJointStepStatsHost.launchRatio(emptyList()), 1e-9)
    }

    @Test
    fun `汇总按阶计数并统计阶内均值`() {
        val results = listOf(
            LashJointStepHost.classify(1.0),
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(3.0),
        )
        val stats = LashJointStepStatsHost.summarize(results)
        assertEquals(3, stats.valid)
        assertEquals(1, LashJointStepStatsHost.countOfStage(results, LashJointStage.SELECT))
        assertEquals(2, LashJointStepStatsHost.countOfStage(results, LashJointStage.SHAVE))
        assertEquals(3.0, stats.meanByStage[LashJointStage.SHAVE.order] ?: 0.0, 1e-9)
    }

    @Test
    fun `下水走完率按合法料计算`() {
        val results = listOf(
            LashJointStepHost.classify(9.0),
            LashJointStepHost.classify(7.0),
        )
        assertEquals(0.5, LashJointStepStatsHost.launchRatio(results), 1e-9)
    }

    @Test
    fun `四道边界值与口径固化一致`() {
        assertEquals(listOf(2.0, 4.0, 6.0, 8.0), LashJointStepHost.boundaries())
        assertTrue(LashJointStepHost.ownershipText().contains("归低阶"))
    }

    @Test
    fun `非正根数耗工回零`() {
        assertEquals(0.0, LashJointStepHost.estimateLabor(LashJointStage.SHAVE, -1), 1e-9)
        assertEquals(0.0, LashJointStepHost.estimateLabor(LashJointStage.SHAVE, 0), 1e-9)
    }

    @Test
    fun `正常耗工为每根耗工乘根数`() {
        assertEquals(3.0, LashJointStepHost.estimateLabor(LashJointStage.SHAVE, 3), 1e-9)
    }

    @Test
    fun `递减工序序列判非单调`() {
        assertFalse(LashJointStepHost.isMonotonic(listOf(3, 2, 1)))
    }

    @Test
    fun `瓶颈阶取压料最多工序`() {
        val results = listOf(
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(1.0)
        )
        assertEquals(LashJointStage.SHAVE, LashJointStepHost.bottleneck(results))
    }

    @Test
    fun `非法占比为非法条数比总数`() {
        val results = listOf(
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(1.0),
            LashJointStepHost.classify(-1.5)
        )
        assertEquals(1.0 / 3.0, LashJointStepStatsHost.invalidRatio(results), 1e-9)
    }

    @Test
    fun `阶内平均竹径按该阶合法料折算`() {
        val results = listOf(
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(1.0)
        )
        assertEquals(3.0, LashJointStepStatsHost.meanDiameterOfStage(results, LashJointStage.SHAVE), 1e-9)
    }

    @Test
    fun `monotonic empty and ascending sequences valid`() {
        assertTrue(LashJointStepHost.isMonotonic(emptyList()))
        assertTrue(LashJointStepHost.isMonotonic(listOf(1, 2, 3)))
    }

    @Test
    fun `stage title out of range and order validity`() {
        assertEquals("未分阶", LashJointStepHost.stageTitle(99))
        assertFalse(LashJointStepHost.isValidStageOrder(0))
    }

    @Test
    fun `upper boundary launch null and select band`() {
        assertNull(LashJointStepHost.upperBoundary(LashJointStage.LAUNCH))
        assertEquals(0.0 to LashJointBoundary.B1, LashJointStepHost.diameterBand(LashJointStage.SELECT))
    }

    @Test
    fun `batch labor totals per stage labor`() {
        val results = listOf(
            LashJointStepHost.classify(3.0),
            LashJointStepHost.classify(9.0),
        )
        assertEquals(1.0 + 0.8, LashJointStepStatsHost.laborTotal(results), 1e-9)
    }
}
