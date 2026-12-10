package io.legado.app.core.host.fishnetknotform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 形制模块测试：正常推算、边界 0/1/极大/NaN、非法入参、幂等与空态全覆盖。 */
class FishnetknotFormHostTest {

    private val host = FishnetknotFormHost()

    @Test
    fun `正常推算目数面积耗线`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, 10.0))
        assertTrue(state is FormState.Ready)
        val result = (state as FormState.Ready).result
        assertEquals(10L, result.meshAlongLength)
        assertEquals(5L, result.meshAlongHeight)
        assertEquals(50L, result.meshTotal)
        assertEquals(5000.0, result.areaMm2, 1e-9)
        assertEquals(300.0, result.borderLineMm, 1e-9)
    }

    @Test
    fun `目数向下取整不足一目不计`() {
        val state = host.evaluate(FormSpec(105.0, 59.0, 10.0))
        val result = (state as FormState.Ready).result
        assertEquals(10L, result.meshAlongLength)
        assertEquals(5L, result.meshAlongHeight)
    }

    @Test
    fun `耗线等于目内线加纲线`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, 10.0))
        val result = (state as FormState.Ready).result
        val expectedPerMesh = 4.0 * 10.0 + 0.15 * 10.0
        assertEquals(expectedPerMesh, result.linePerMeshMm, 1e-9)
        assertEquals(50.0 * expectedPerMesh + 300.0, result.lineTotalMm, 1e-9)
    }

    @Test
    fun `填充率落在零到一之间`() {
        val state = host.evaluate(FormSpec(103.0, 57.0, 10.0))
        val result = (state as FormState.Ready).result
        assertTrue(result.fillRatio in 0.0..1.0)
    }

    @Test
    fun `零网目尺寸判非正不除零`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, 0.0))
        assertTrue(state is FormState.Failed)
        assertEquals(FormErrorCode.MeshNonPositive, (state as FormState.Failed).code)
    }

    @Test
    fun `负网目尺寸判非正`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, -3.0))
        assertEquals(FormErrorCode.MeshNonPositive, (state as FormState.Failed).code)
    }

    @Test
    fun `网长 NaN 判非有限`() {
        val state = host.evaluate(FormSpec(Double.NaN, 50.0, 10.0))
        assertEquals(FormErrorCode.LengthNotFinite, (state as FormState.Failed).code)
    }

    @Test
    fun `网高 NaN 判非有限`() {
        val state = host.evaluate(FormSpec(100.0, Double.NaN, 10.0))
        assertEquals(FormErrorCode.HeightNotFinite, (state as FormState.Failed).code)
    }

    @Test
    fun `网目 NaN 判非有限先于除零`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, Double.NaN))
        assertEquals(FormErrorCode.MeshNotFinite, (state as FormState.Failed).code)
    }

    @Test
    fun `负网高判非正`() {
        val state = host.evaluate(FormSpec(100.0, -4.0, 10.0))
        assertEquals(FormErrorCode.HeightNonPositive, (state as FormState.Failed).code)
    }

    @Test
    fun `负网长判非正`() {
        val state = host.evaluate(FormSpec(-10.0, 50.0, 10.0))
        assertEquals(FormErrorCode.LengthNonPositive, (state as FormState.Failed).code)
    }

    @Test
    fun `超巨网长判越限`() {
        val state = host.evaluate(FormSpec(2_000_000.0, 50.0, 10.0))
        assertEquals(FormErrorCode.LengthOverLimit, (state as FormState.Failed).code)
    }

    @Test
    fun `网目低于下限判细目越界`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, 0.05))
        assertEquals(FormErrorCode.MeshBelowLimit, (state as FormState.Failed).code)
    }

    @Test
    fun `网目超粗上限判越限`() {
        val state = host.evaluate(FormSpec(100.0, 50.0, 600.0))
        assertEquals(FormErrorCode.MeshOverLimit, (state as FormState.Failed).code)
    }

    @Test
    fun `边界最小值可接受`() {
        val state = host.evaluate(FormSpec(0.1, 0.1, 0.1))
        assertTrue(state is FormState.Ready)
        assertEquals(1L, (state as FormState.Ready).result.meshTotal)
    }

    @Test
    fun `同规格两次推算结果幂等一致`() {
        val spec = FormSpec(120.0, 64.0, 8.0)
        val first = host.evaluate(spec)
        val second = host.evaluate(spec)
        assertEquals(first, second)
    }

    @Test
    fun `预筛接口与状态机结论一致`() {
        assertTrue(host.isAcceptable(FormSpec(80.0, 40.0, 5.0)))
        assertTrue(!host.isAcceptable(FormSpec(0.0, 40.0, 5.0)))
    }

    @Test
    fun `统计聚合器记录两条且空态基线非空`() {
        val accumulator = FormStatsAccumulator()
        assertTrue(accumulator.isEmpty())
        val first = (host.evaluate(FormSpec(100.0, 50.0, 10.0)) as FormState.Ready).result
        val second = (host.evaluate(FormSpec(80.0, 40.0, 8.0)) as FormState.Ready).result
        accumulator.record(first)
        accumulator.record(second)
        val stats = accumulator.snapshot()
        assertEquals(2, stats.evaluatedCount)
        assertNotNull(FormStats.Empty)
        assertTrue(stats.lineSanity())
    }

    @Test
    fun `主例结节余料占比密度线径线束排行列数排程`() {
        val result = (host.evaluate(FormSpec(100.0, 50.0, 10.0)) as FormState.Ready).result
        assertEquals(65L, host.knotCount(result))
        assertEquals(0.0, host.lengthRemainderMm(result), 1e-9)
        assertEquals(0.0, host.heightRemainderMm(result), 1e-9)
        assertTrue(host.fitsExactly(result))
        assertEquals(2075.0 / 2375.0, host.meshLineRatio(result), 1e-9)
        assertEquals(300.0 / 2375.0, host.borderLineRatio(result), 1e-9)
        assertEquals(0.01, host.meshDensity(result), 1e-9)
        assertEquals(5000.0, host.occupiedAreaMm2(result), 1e-9)
        assertEquals(0.0, host.wasteRatio(result), 1e-9)
        assertEquals(0.0, host.wasteAreaMm2(result), 1e-9)
        assertEquals(0.2, host.estimateLineThicknessMm(10.0), 1e-9)
        assertEquals(1L, host.bundleCount(result.lineTotalMm))
        assertEquals(10L, host.columns(result))
        assertEquals(5L, host.rows(result))
        assertEquals(4.15, host.linePerMeshFactor(), 1e-9)

        val schedule = host.buildSchedule(result)
        assertEquals(65L, schedule.knotCount)
        assertEquals(1L, schedule.bundleCount)
        assertEquals(0.0, schedule.wasteRatio, 1e-9)
        assertTrue(schedule.fitsExactly)

        val other = (host.evaluate(FormSpec(80.0, 40.0, 8.0)) as FormState.Ready).result
        assertTrue(host.compareByCapacity(result, other) > 0)
    }

    @Test
    fun `非满排余料损耗面积与聚合器累计档位`() {
        val loose = (host.evaluate(FormSpec(105.0, 59.0, 10.0)) as FormState.Ready).result
        assertEquals(5.0, host.lengthRemainderMm(loose), 1e-9)
        assertEquals(9.0, host.heightRemainderMm(loose), 1e-9)
        assertTrue(!host.fitsExactly(loose))
        assertEquals(5000.0, host.occupiedAreaMm2(loose), 1e-9)
        assertEquals(1195.0, host.wasteAreaMm2(loose), 1e-9)
        assertEquals(1.0 - 5000.0 / 6195.0, host.wasteRatio(loose), 1e-9)

        val accumulator = FormStatsAccumulator()
        val first = (host.evaluate(FormSpec(100.0, 50.0, 10.0)) as FormState.Ready).result
        val second = (host.evaluate(FormSpec(80.0, 40.0, 8.0)) as FormState.Ready).result
        accumulator.record(first)
        accumulator.record(second)
        val stats = accumulator.snapshot()
        assertEquals(100L, stats.meshTotal)
        assertEquals(4275.0, stats.lineTotalMm, 1e-9)
        assertEquals(8200.0, stats.areaMm2, 1e-9)
        assertEquals(1.0, stats.fillRatio, 1e-9)
        assertEquals(2137.5, accumulator.averageLinePerNet(), 1e-9)
        assertEquals(50L, accumulator.averageMeshPerNet())
        assertEquals(100.0 / 8200.0, accumulator.overallDensity(), 1e-9)
        assertEquals(4100.0, accumulator.averageAreaMm2(), 1e-9)
        assertEquals(540.0, accumulator.borderLineTotalMm(), 1e-9)
        assertEquals("中网", accumulator.sizeBand())
        assertEquals("高利用", accumulator.utilizationBand())
        assertEquals("中料", accumulator.materialBand())
        assertEquals(0.0, accumulator.lineBalanceGap(0.6, 0.6), 1e-9)

        val emptyAcc = FormStatsAccumulator()
        assertTrue(emptyAcc.isEmpty())
        assertEquals(0.0, emptyAcc.averageLinePerNet(), 1e-9)
        assertEquals(0L, emptyAcc.averageMeshPerNet())
        assertEquals(0.0, emptyAcc.overallDensity(), 1e-9)
        assertEquals("空身", emptyAcc.sizeBand())
    }
}
