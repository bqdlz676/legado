package io.legado.app.core.host.claymodelstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模塑分阶主管测试：覆盖五阶区间、边界归属、非法入参、幂等与空态统计。
 * 边界归属口径：上界归湿阶（早阶），与 Host 注释一致。
 */
class ClaymodelStepHostTest {

    private val host = ClaymodelStepHost()

    @Test
    fun `高含水率落入制泥阶`() {
        val result = host.classify(30.0)
        assertEquals(ClaystepCode.OK, result.errorCode)
        assertEquals(ClaystepStage.LIANI.index, result.stageIndex)
    }

    @Test
    fun `偏湿区间落入塑形阶`() {
        val result = host.classify(24.0)
        assertEquals(ClaystepStage.SUXING.index, result.stageIndex)
    }

    @Test
    fun `收敛区间落入合模阶`() {
        val result = host.classify(20.0)
        assertEquals(ClaystepStage.HEMO.index, result.stageIndex)
    }

    @Test
    fun `略干区间落入修坯阶`() {
        val result = host.classify(16.0)
        assertEquals(ClaystepStage.XIUPI.index, result.stageIndex)
    }

    @Test
    fun `近干含水率落入入窑阶`() {
        val result = host.classify(10.0)
        assertEquals(ClaystepStage.RUYAO.index, result.stageIndex)
    }

    @Test
    fun `边界二十六归入制泥阶`() {
        val result = host.classify(26.0)
        assertEquals(ClaystepStage.LIANI.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun `边界二十二归入塑形阶`() {
        val result = host.classify(22.0)
        assertEquals(ClaystepStage.SUXING.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun `边界十八归入合模阶`() {
        val result = host.classify(18.0)
        assertEquals(ClaystepStage.HEMO.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun `边界十四归入修坯阶`() {
        val result = host.classify(14.0)
        assertEquals(ClaystepStage.XIUPI.index, result.stageIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun `零含水率归入入窑阶且合法`() {
        val result = host.classify(0.0)
        assertEquals(ClaystepCode.OK, result.errorCode)
        assertEquals(ClaystepStage.RUYAO.index, result.stageIndex)
    }

    @Test
    fun `NaN 返回非有限错误码`() {
        val result = host.classify(Double.NaN)
        assertEquals(ClaystepCode.ERR_NON_FINITE, result.errorCode)
        assertEquals(0, result.stageIndex)
    }

    @Test
    fun `负含水率返回越界错误码`() {
        val result = host.classify(-5.0)
        assertEquals(ClaystepCode.ERR_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `超上限含水率返回越界错误码`() {
        val result = host.classify(65.0)
        assertEquals(ClaystepCode.ERR_OUT_OF_RANGE, result.errorCode)
    }

    @Test
    fun `同一含水率两次落阶一致具备幂等性`() {
        val first = host.classify(19.5)
        val second = host.classify(19.5)
        assertEquals(first.stageIndex, second.stageIndex)
        assertEquals(first.boundaryHit, second.boundaryHit)
    }

    @Test
    fun `批量落阶逐条保留结果不抛异常`() {
        val results = host.classifyAll(listOf(30.0, 20.0, 8.0, Double.NaN, -1.0))
        assertEquals(5, results.size)
        assertFalse(results.all { it.errorCode == ClaystepCode.OK })
    }

    @Test
    fun `空批统计返回零值不抛异常`() {
        val stats = ClaymodelStepStats()
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.avgMoisture, 1e-9)
    }

    private fun snap(m: Double) = ClaystepSnapshot(m, host.classify(m))

    @Test
    fun `describe valid label and invalid empty`() {
        assertTrue(host.describe(30.0).contains("制泥"))
        assertEquals("", host.describe(Double.NaN))
    }

    @Test
    fun `groupByStage keeps valid only and splits wet dry`() {
        val results = host.classifyAll(listOf(30.0, 20.0, Double.NaN))
        val groups = host.groupByStage(results)
        assertEquals(2, groups.size)
        assertTrue(groups.containsKey(ClaystepStage.LIANI.index))
        val (wet, dry) = host.splitWetDry(host.classifyAll(listOf(30.0, 10.0)))
        assertEquals(1, wet.size)
        assertEquals(1, dry.size)
    }

    @Test
    fun `edge points fixed wet to dry order`() {
        assertEquals(listOf(26.0, 22.0, 18.0, 14.0), host.edgePoints())
    }

    @Test
    fun `registry range and label lookup`() {
        assertEquals(26.0, ClaystepRegistry.rangeOf(1)!!.lower, 1e-9)
        assertEquals("", ClaystepRegistry.labelOf(99))
    }

    @Test
    fun `stats summarize valid invalid distribution and average`() {
        val snaps = listOf(snap(30.0), snap(22.0), snap(10.0), snap(Double.NaN))
        val summary = ClaymodelStepStats().summarize(snaps)
        assertEquals(4, summary.total)
        assertEquals(3, summary.valid)
        assertEquals(1, summary.invalid)
        assertEquals(1, summary.stageDistribution[ClaystepStage.LIANI.index])
        assertEquals(20.666666666666668, summary.avgMoisture, 1e-9)
        assertEquals(1, summary.boundaryHitCount)
    }

    @Test
    fun `stats ratio boundary records wet ratio and hit ratio`() {
        val snaps = listOf(snap(30.0), snap(22.0), snap(10.0), snap(Double.NaN))
        val stats = ClaymodelStepStats()
        assertEquals(1.0 / 3.0, stats.stageRatio(snaps)[ClaystepStage.LIANI.index]!!, 1e-9)
        assertEquals(listOf(22.0), stats.boundaryRecords(snaps))
        assertEquals(2.0 / 3.0, stats.wetRatio(snaps), 1e-9)
        assertEquals(1.0 / 3.0, stats.boundaryHitRatio(snaps), 1e-9)
    }

    @Test
    fun `stats average by stage records labels and dominant`() {
        val snaps = listOf(snap(30.0), snap(22.0), snap(10.0), snap(Double.NaN))
        val stats = ClaymodelStepStats()
        assertEquals(30.0, stats.avgMoistureByStage(snaps)[ClaystepStage.LIANI.index]!!, 1e-9)
        assertEquals(1, stats.recordsOfStage(snaps, ClaystepStage.RUYAO.index).size)
        assertEquals(ClaystepStage.LIANI.label, stats.stageLabels(snaps)[ClaystepStage.LIANI.index])
        assertEquals(ClaystepStage.LIANI.index, stats.dominantStage(snaps))
    }
}
