package io.legado.app.core.host.inlaygold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底场景单元测试（JUnit4）。
 * 覆盖：空胎体 / 零面积 / 负曲率 / 全 NaN / 极巨 / 极微，含确定值、有限性、幂等、空态、批量统计。
 */
class InlaygoldHostTest {

    @Test
    fun `空胎体回落零值并标记兜底`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueEmpty())
        assertEquals(InlaygoldStatus.EMPTY_BLANK, out.status)
        assertTrue(out.recovered)
        assertEquals(0.0, out.fallbackAreaCm2, 0.0)
        assertEquals(0, out.fallbackCorners)
    }

    @Test
    fun `零面积判 ZERO_AREA`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueZeroArea())
        assertEquals(InlaygoldStatus.ZERO_AREA, out.status)
        assertEquals(0.0, out.fallbackAreaCm2, 0.0)
    }

    @Test
    fun `负曲率判 NEGATIVE_CURVATURE 并夹到 0`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueNegativeCurvature())
        assertEquals(InlaygoldStatus.NEGATIVE_CURVATURE, out.status)
        assertEquals(0.0, out.fallbackCurvature, 0.0)
        assertTrue(out.fallbackAreaCm2 > 0.0)
    }

    @Test
    fun `全 NaN 判 ALL_NAN 且产出有限`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueAllNan())
        assertEquals(InlaygoldStatus.ALL_NAN, out.status)
        assertTrue(out.valuesFinite)
        assertEquals(0.0, out.fallbackAreaCm2, 0.0)
        assertEquals(0.0, out.fallbackVolumeMl, 0.0)
    }

    @Test
    fun `极巨面积判 OVERSIZED 并夹到上限`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueOversized())
        assertEquals(InlaygoldStatus.OVERSIZED, out.status)
        assertEquals(InlaygoldRescueResult.AREA_UPPER_LIMIT, out.fallbackAreaCm2, 0.0)
        assertTrue(out.fallbackAreaCm2 <= InlaygoldRescueResult.AREA_UPPER_LIMIT)
    }

    @Test
    fun `极微面积判 UNDERSCALED 并夹到下限`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueUnderscaled())
        assertEquals(InlaygoldStatus.UNDERSCALED, out.status)
        assertEquals(InlaygoldRescueResult.AREA_LOWER_LIMIT, out.fallbackAreaCm2, 0.0)
        assertTrue(out.fallbackAreaCm2 >= InlaygoldRescueResult.AREA_LOWER_LIMIT)
    }

    @Test
    fun `正常入参直通且不标记兜底`() {
        val out = InlaygoldHost.diagnose(true, 300.0, 0.4, 4, 36.0)
        assertEquals(InlaygoldStatus.OK, out.status)
        assertFalse(out.recovered)
        assertEquals(300.0, out.fallbackAreaCm2, 0.0)
    }

    @Test
    fun `六种工厂诊断结果均非 null`() {
        val inputs = listOf(
            InlaygoldHost.rescueEmpty(),
            InlaygoldHost.rescueZeroArea(),
            InlaygoldHost.rescueNegativeCurvature(),
            InlaygoldHost.rescueAllNan(),
            InlaygoldHost.rescueOversized(),
            InlaygoldHost.rescueUnderscaled()
        )
        inputs.forEach { input ->
            assertTrue(InlaygoldHost.diagnose(input) !== null)
        }
        assertEquals(6, inputs.size)
    }

    @Test
    fun `同一输入两次诊断幂等`() {
        val input = InlaygoldHost.rescueNegativeCurvature()
        assertEquals(InlaygoldHost.diagnose(input), InlaygoldHost.diagnose(input))
    }

    @Test
    fun `所有兜底产出数值有限非负`() {
        listOf(
            InlaygoldHost.rescueEmpty(),
            InlaygoldHost.rescueZeroArea(),
            InlaygoldHost.rescueNegativeCurvature(),
            InlaygoldHost.rescueAllNan(),
            InlaygoldHost.rescueOversized(),
            InlaygoldHost.rescueUnderscaled()
        ).forEach {
            val out = InlaygoldHost.diagnose(it)
            assertTrue(out.valuesFinite)
            assertTrue(out.fallbackVolumeMl >= 0.0)
        }
    }

    @Test
    fun `空批统计回落兜底`() {
        val stats = emptyList<InlaygoldRescueResult>().summarizeInlaygold()
        assertEquals(0, stats.totalCount)
        assertEquals(0, stats.recoveredCount)
        assertTrue(stats.allValuesFinite)
        assertEquals(0.0, stats.recoveryRatio, 0.0)
    }

    @Test
    fun `批量统计按状态计数并算回收率`() {
        val list = listOf(
            InlaygoldHost.diagnose(InlaygoldHost.rescueEmpty()),
            InlaygoldHost.diagnose(InlaygoldHost.rescueZeroArea()),
            InlaygoldHost.diagnose(true, 300.0, 0.4, 4, 36.0)
        )
        val stats = list.summarizeInlaygold()
        assertEquals(3, stats.totalCount)
        assertEquals(2, stats.recoveredCount)
        assertEquals(1, stats.okCount)
        assertEquals(2.0 / 3.0, stats.recoveryRatio, 0.001)
        assertTrue(stats.statusHistogram.containsKey(InlaygoldStatus.EMPTY_BLANK))
    }

    @Test
    fun `负边角数夹到 0`() {
        val out = InlaygoldHost.diagnose(true, 200.0, 0.3, -5, 20.0)
        assertEquals(0, out.fallbackCorners)
    }

    @Test
    fun `全 NaN 产出不带任何 NaN 字段`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueAllNan())
        assertFalse(out.fallbackAreaCm2.isNaN())
        assertFalse(out.fallbackCurvature.isNaN())
        assertFalse(out.fallbackVolumeMl.isNaN())
    }

    @Test
    fun `超巨件曲率仍夹在 0 到 1`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueOversized())
        assertTrue(out.fallbackCurvature in 0.0..1.0)
    }

    @Test
    fun `极微件耗漆量非负`() {
        val out = InlaygoldHost.diagnose(InlaygoldHost.rescueUnderscaled())
        assertTrue(out.fallbackVolumeMl >= 0.0)
    }

    @Test
    fun `clamp area finite and bounds`() {
        assertEquals(0.0, InlaygoldHost.clampArea(Double.NaN), 0.0)
        assertEquals(InlaygoldRescueResult.AREA_LOWER_LIMIT,
            InlaygoldHost.clampArea(1.0e-9), 0.0)
        assertEquals(InlaygoldRescueResult.AREA_UPPER_LIMIT,
            InlaygoldHost.clampArea(1.0e9), 0.0)
    }

    @Test
    fun `clamp curvature to zero one and nan`() {
        assertEquals(1.0, InlaygoldHost.clampCurvature(2.0), 0.0)
        assertEquals(0.0, InlaygoldHost.clampCurvature(Double.NaN), 0.0)
    }

    @Test
    fun `rule lookup and fallback kinds count`() {
        assertEquals(InlaygoldStatus.OK, InlaygoldHost.ruleFor(InlaygoldStatus.OK).status)
        assertEquals(6, InlaygoldHost.fallbackKinds().size)
    }

    @Test
    fun `negative volume clamped to zero`() {
        val out = InlaygoldHost.diagnose(true, 200.0, 0.3, 2, -5.0)
        assertEquals(0.0, out.fallbackVolumeMl, 0.0)
    }

    @Test
    fun `stats max area ok ratio and fallback kind count`() {
        val list = listOf(
            InlaygoldHost.diagnose(InlaygoldHost.rescueOversized()),
            InlaygoldHost.diagnose(true, 300.0, 0.4, 4, 36.0),
        )
        val stats = list.summarizeInlaygold()
        assertTrue(stats.maxFallbackAreaCm2 > 0.0)
        assertEquals(0.5, stats.okRatio, 0.001)
        assertEquals(1, stats.fallbackKindCount)
    }
}
