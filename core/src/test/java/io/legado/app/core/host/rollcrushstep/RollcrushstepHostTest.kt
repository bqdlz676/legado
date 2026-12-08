package io.legado.app.core.host.rollcrushstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RollcrushstepHost 单测：覆盖五阶工序判定、四档目数落档、
 * 边界值高阶归属、NaN/负值兜底、幂等与空态汇总。
 */
class RollcrushstepHostTest {

    private val host = RollcrushstepHost()
    private val stats = RollcrushstepStats()

    private fun input(
        mesh: Double,
        cleaned: Boolean = true,
        loaded: Boolean = true,
        coarseDone: Boolean = true,
        fineDone: Boolean = true
    ) = RollcrushstepInput(mesh, cleaned, loaded, coarseDone, fineDone)

    @Test
    fun `未净槽落在 CLEAN 阶`() {
        val result = host.classify(input(60.0, cleaned = false))
        assertEquals(MillStage.CLEAN, result.stage)
    }

    @Test
    fun `净槽未投料落在 LOAD 阶`() {
        val result = host.classify(input(60.0, loaded = false))
        assertEquals(MillStage.LOAD, result.stage)
    }

    @Test
    fun `投料后粗碾未完落在 COARSE 阶`() {
        val result = host.classify(input(60.0, coarseDone = false))
        assertEquals(MillStage.COARSE, result.stage)
    }

    @Test
    fun `粗碾完成细碾未完落在 FINE 阶`() {
        val result = host.classify(input(60.0, fineDone = false))
        assertEquals(MillStage.FINE, result.stage)
    }

    @Test
    fun `细碾完成落在 SIFT 阶`() {
        val result = host.classify(input(60.0))
        assertEquals(MillStage.SIFT, result.stage)
    }

    @Test
    fun `20 目落粗粉档`() {
        assertEquals(PowderGrade.COARSE, host.classify(input(20.0)).grade)
    }

    @Test
    fun `40 目整归中粉高阶归属`() {
        val result = host.classify(input(RollcrushstepBounds.MESH_COARSE_MAX))
        assertEquals(PowderGrade.MEDIUM, result.grade)
        assertTrue(result.boundaryNote.contains("高阶"))
    }

    @Test
    fun `60 目落中粉档`() {
        assertEquals(PowderGrade.MEDIUM, host.classify(input(60.0)).grade)
    }

    @Test
    fun `80 目整归细粉高阶归属`() {
        val result = host.classify(input(RollcrushstepBounds.MESH_MEDIUM_MAX))
        assertEquals(PowderGrade.FINE, result.grade)
        assertTrue(result.boundaryNote.contains("高阶"))
    }

    @Test
    fun `100 目落细粉档`() {
        assertEquals(PowderGrade.FINE, host.classify(input(100.0)).grade)
    }

    @Test
    fun `120 目整归极细粉高阶归属`() {
        val result = host.classify(input(RollcrushstepBounds.MESH_FINE_MAX))
        assertEquals(PowderGrade.ULTRA_FINE, result.grade)
        assertTrue(result.boundaryNote.contains("高阶"))
    }

    @Test
    fun `200 目落极细粉档`() {
        assertEquals(PowderGrade.ULTRA_FINE, host.classify(input(200.0)).grade)
    }

    @Test
    fun `目数 NaN 回退粗粉兜底且不抛异常`() {
        val result = host.classify(input(Double.NaN))
        assertEquals(PowderGrade.COARSE, result.grade)
        assertTrue(result.boundaryNote.contains("非法"))
    }

    @Test
    fun `负目数回退粗粉兜底`() {
        val result = host.classify(input(-12.0))
        assertEquals(PowderGrade.COARSE, result.grade)
    }

    @Test
    fun `正无穷目数回退粗粉兜底不落极细档`() {
        val result = host.classify(input(Double.POSITIVE_INFINITY))
        assertEquals(PowderGrade.COARSE, result.grade)
        assertTrue(result.boundaryNote.contains("非法"))
        assertFalse(result.grade == PowderGrade.ULTRA_FINE)
    }

    @Test
    fun `1 目落粗粉边界内侧`() {
        assertEquals(PowderGrade.COARSE, host.classify(input(1.0)).grade)
    }

    @Test
    fun `极大目数落极细粉档`() {
        assertEquals(PowderGrade.ULTRA_FINE, host.classify(input(100000.0)).grade)
    }

    @Test
    fun `同一输入两次落档幂等相等`() {
        val first = host.classify(input(80.0))
        val second = host.classify(input(80.0))
        assertEquals(first.stage, second.stage)
        assertEquals(first.grade, second.grade)
        assertEquals(first.lowerMesh, second.lowerMesh, 1e-9)
        assertEquals(first.upperMesh, second.upperMesh, 1e-9)
    }

    @Test
    fun `空批次汇总回全零分布`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.ultraFineCount)
        assertEquals(0, summary.invalidMeshCount)
    }

    @Test
    fun `汇总按阶位与档级分桶计数`() {
        val results = listOf(
            host.classify(input(30.0, cleaned = false)),
            host.classify(input(60.0)),
            host.classify(input(120.0))
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.stageCounts[MillStage.CLEAN])
        assertEquals(1, summary.gradeCounts[PowderGrade.ULTRA_FINE])
    }

    @Test
    fun `后段阶位有记录而前段为空判跳阶`() {
        val results = listOf(host.classify(input(100.0)))
        assertTrue(stats.hasStageGap(results))
    }

    @Test
    fun `工序连续无跳阶时不告警`() {
        val results = listOf(
            host.classify(input(30.0, cleaned = false)),
            host.classify(input(60.0, loaded = false)),
            // 补到相邻的 COARSE 阶，使 CLEAN/LOAD/COARSE 连续；原全 true 直落 SIFT 跳过中间阶被误判跳阶。
            host.classify(input(100.0, coarseDone = false))
        )
        assertFalse(stats.hasStageGap(results))
    }

    @Test
    fun `细粉及以上达标率按口径计算`() {
        val results = listOf(
            host.classify(input(60.0)),
            host.classify(input(100.0)),
            host.classify(input(150.0))
        )
        assertEquals(2.0 / 3.0, stats.fineRate(results), 1e-9)
    }

    @Test
    fun `空批次达标率记零`() {
        assertEquals(0.0, stats.fineRate(emptyList()), 1e-9)
    }

    @Test
    fun `工时基础值为正无穷时归下限兜底不产生 Inf 工时`() {
        val safe = host.estimateStageMinutes(MillStage.CLEAN, Double.POSITIVE_INFINITY)
        assertFalse(safe.isInfinite())
        assertFalse(safe.isNaN())
        assertEquals(RollcrushstepBounds.MIN_STAGE_MINUTES * 0.15, safe, 1e-9)
    }
}
