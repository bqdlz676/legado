package io.legado.app.core.host.sidehallstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台基层阶测试：覆盖五档正常落阶、边界等值归属、负高与 NaN 兜底、强制层级、幂等与空态。
 */
class SidehallStepHostTest {

    private val host = SidehallStepHost()

    /** 素土档：高度不足一阶 */
    @Test
    fun soil_band() {
        val result = host.classifyRaw(0.05)
        assertEquals(StepTier.SOIL, result.tier)
        assertTrue(result.normalized)
    }

    /** 单阶档：一层踏跺高度 */
    @Test
    fun single_band() {
        val result = host.classifyRaw(0.30)
        assertEquals(StepTier.SINGLE, result.tier)
    }

    /** 双阶档：两层踏跺高度 */
    @Test
    fun double_band() {
        val result = host.classifyRaw(0.60)
        assertEquals(StepTier.DOUBLE, result.tier)
    }

    /** 三阶档：三层踏跺高度 */
    @Test
    fun triple_band() {
        val result = host.classifyRaw(1.20)
        assertEquals(StepTier.TRIPLE, result.tier)
    }

    /** 须弥座档：高级石座高度 */
    @Test
    fun sumeru_band() {
        val result = host.classifyRaw(2.50)
        assertEquals(StepTier.SUMERU, result.tier)
    }

    /** 等值归属：0.15 为单阶下界，归入单阶而非素土 */
    @Test
    fun boundary_015_belongs_single() {
        assertEquals(StepTier.SINGLE, host.classifyRaw(EDGE_SINGLE).tier)
    }

    /** 等值归属：0.45 为双阶下界，归入双阶 */
    @Test
    fun boundary_045_belongs_double() {
        assertEquals(StepTier.DOUBLE, host.classifyRaw(EDGE_DOUBLE).tier)
    }

    /** 等值归属：0.90 为三阶下界，归入三阶 */
    @Test
    fun boundary_090_belongs_triple() {
        assertEquals(StepTier.TRIPLE, host.classifyRaw(EDGE_TRIPLE).tier)
    }

    /** 等值归属：1.80 为须弥座下界，归入须弥座 */
    @Test
    fun boundary_180_belongs_sumeru() {
        assertEquals(StepTier.SUMERU, host.classifyRaw(EDGE_SUMERU).tier)
    }

    /** 非标准层级：负高写死归素土，标记异常且非标准 */
    @Test
    fun negative_fallback_soil() {
        val result = host.classifyRaw(-0.8)
        assertEquals(StepTier.SOIL, result.tier)
        assertEquals(StepCode.WARN_NEGATIVE, result.code)
        assertFalse(result.normalized)
    }

    /** 非数兜底：NaN 归素土并标记非法，不抛异常 */
    @Test
    fun nan_fallback_soil() {
        val result = host.classifyRaw(Double.NaN)
        assertEquals(StepTier.SOIL, result.tier)
        assertEquals(StepCode.ERR_NAN, result.code)
        assertNotNull(result.note)
    }

    /** 强制层级：人工指定覆盖高度判定 */
    @Test
    fun forced_override() {
        val result = host.classify(StepInput(0.20, StepTier.SUMERU))
        assertEquals(StepTier.SUMERU, result.tier)
        assertEquals(StepCode.OK_FORCED, result.code)
        assertFalse(result.normalized)
    }

    /** 幂等：同一高度两次落档结果一致 */
    @Test
    fun classify_idempotent() {
        val first = host.classifyRaw(0.66)
        val second = host.classifyRaw(0.66)
        assertEquals(first.tier, second.tier)
        assertEquals(first.code, second.code)
        assertEquals(first.lower, second.lower, 1e-9)
    }

    /** 最近边界距离：0.30 距 0.15 与 0.45 均为 0.15 */
    @Test
    fun nearest_edge_distance() {
        assertEquals(0.15, host.nearestEdgeDistance(0.30), 1e-9)
    }

    /** 边界区间：单阶档下界 0.15、上界 0.45 */
    @Test
    fun bounds_of_single() {
        val bounds = host.boundsOf(StepTier.SINGLE)
        assertEquals(0.15, bounds.first, 1e-9)
        assertEquals(0.45, bounds.second, 1e-9)
    }

    /** 汇总：五档计数与标准/异常分流正确 */
    @Test
    fun summarize_tier_counts() {
        val inputs = listOf(0.05 to host.classifyRaw(0.05), 0.60 to host.classifyRaw(0.60), -0.5 to host.classifyRaw(-0.5))
        val stats = SidehallStepStats().summarize(inputs)
        assertEquals(3, stats.sourceCount)
        assertEquals(2, stats.standardCount)
        assertEquals(1, stats.abnormalCount)
        val soilCount = stats.tierCounts.first { it.tier == StepTier.SOIL }.count
        assertEquals(2, soilCount)
    }

    /** 空态：空批次汇总返回全零对象 */
    @Test
    fun summarize_empty() {
        val stats = SidehallStepStats().summarize(emptyList())
        assertEquals(0, stats.sourceCount)
        assertEquals(0.0, stats.abnormalRatio, 1e-9)
    }

    /** 标准判读：OK 码才视为标准层级 */
    @Test
    fun is_standard_only_ok() {
        assertTrue(host.isStandard(host.classifyRaw(0.30)))
        assertFalse(host.isStandard(host.classifyRaw(-1.0)))
    }
}
