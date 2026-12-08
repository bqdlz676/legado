package io.legado.app.core.host.ocarinaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 陶哨形制模块测试：正常、边界、非法入参、幂等、空态、汇总分流。 */
class OcarinaFormHostTest {

    private val host = OcarinaFormHost()
    private val stats = OcarinaFormStats()

    private fun validInput() = FormInput(
        cavityVolumeCm3 = 60.0,
        wallThicknessMm = 2.5,
        mouthAreaMm2 = 12.0
    )

    @Test
    fun `合法输入返回 OK 且基频为正`() {
        val result = host.estimate(validInput())
        assertEquals(FormErrorCode.OK, result.code)
        assertTrue(result.baseFreqHz > 0.0)
    }

    @Test
    fun `合法输入音孔数落在零到八之间`() {
        val result = host.estimate(validInput())
        assertTrue(result.feasibleHoleCount >= 0)
        assertTrue(result.feasibleHoleCount <= FormBounds.MAX_HOLES)
    }

    @Test
    fun `合法输入需泥量为正`() {
        val result = host.estimate(validInput())
        assertTrue(result.clayMassGrams > 0.0)
    }

    @Test
    fun `合法输入内壁面积为正`() {
        val result = host.estimate(validInput())
        assertTrue(result.innerSurfaceAreaMm2 > 0.0)
    }

    @Test
    fun `容积 NaN 判 VOLUME_NAN`() {
        val result = host.estimate(FormInput(Double.NaN, 2.5, 12.0))
        assertEquals(FormErrorCode.VOLUME_NAN, result.code)
    }

    @Test
    fun `容积低于下限判 VOLUME_LOW`() {
        val result = host.estimate(FormInput(0.2, 2.5, 12.0))
        assertEquals(FormErrorCode.VOLUME_LOW, result.code)
    }

    @Test
    fun `容积超过上限判 VOLUME_HIGH`() {
        val result = host.estimate(FormInput(9000.0, 2.5, 12.0))
        assertEquals(FormErrorCode.VOLUME_HIGH, result.code)
    }

    @Test
    fun `壁厚 NaN 判 WALL_NAN`() {
        val result = host.estimate(FormInput(60.0, Double.NaN, 12.0))
        assertEquals(FormErrorCode.WALL_NAN, result.code)
    }

    @Test
    fun `零壁厚判 WALL_LOW`() {
        val result = host.estimate(FormInput(60.0, 0.0, 12.0))
        assertEquals(FormErrorCode.WALL_LOW, result.code)
    }

    @Test
    fun `壁厚超过上限判 WALL_HIGH`() {
        val result = host.estimate(FormInput(60.0, 30.0, 12.0))
        assertEquals(FormErrorCode.WALL_HIGH, result.code)
    }

    @Test
    fun `哨口 NaN 判 MOUTH_NAN`() {
        val result = host.estimate(FormInput(60.0, 2.5, Double.NaN))
        assertEquals(FormErrorCode.MOUTH_NAN, result.code)
    }

    @Test
    fun `零哨口面积判 MOUTH_LOW`() {
        val result = host.estimate(FormInput(60.0, 2.5, 0.0))
        assertEquals(FormErrorCode.MOUTH_LOW, result.code)
    }

    @Test
    fun `哨口面积超上限判 MOUTH_HIGH`() {
        val result = host.estimate(FormInput(60.0, 2.5, 800.0))
        assertEquals(FormErrorCode.MOUTH_HIGH, result.code)
    }

    @Test
    fun `同一入参两次估计结果一致（幂等）`() {
        val first = host.estimate(validInput())
        val second = host.estimate(validInput())
        assertEquals(first.baseFreqHz, second.baseFreqHz, 1e-9)
        assertEquals(first.feasibleHoleCount, second.feasibleHoleCount)
        assertEquals(first.clayMassGrams, second.clayMassGrams, 1e-9)
    }

    @Test
    fun `非法结果数值全部落零`() {
        val result = host.estimate(FormInput(-3.0, 0.0, 0.0))
        assertEquals(0.0, result.baseFreqHz, 1e-9)
        assertEquals(0, result.feasibleHoleCount)
        assertEquals(0.0, result.clayMassGrams, 1e-9)
    }

    @Test
    fun `空批次汇总不除零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.avgFreqHz, 1e-9)
        assertEquals(0.0, summary.totalClayGrams, 1e-9)
    }

    @Test
    fun `混合批次合法件占比正确`() {
        val results = listOf(host.estimate(validInput()), host.estimate(FormInput(-1.0, 1.0, 1.0)))
        val summary = stats.summarize(results)
        assertEquals(2, summary.total)
        assertEquals(1, summary.validCount)
        assertEquals(0.5, stats.validFraction(summary), 1e-9)
    }

    @Test
    fun `validator helpers fixed conversions and sqrt guard`() {
        assertEquals(60000.0, FormValidator.toCubicMm(60.0), 1e-9)
        assertEquals(Math.PI * 6.25, FormValidator.holeFootprintMm2(), 1e-9)
        assertEquals(3.0, FormValidator.safeSqrt(9.0), 1e-9)
        assertEquals(0.0, FormValidator.safeSqrt(-4.0), 1e-9)
        assertEquals(0.0, FormValidator.safeSqrt(Double.NaN), 1e-9)
        assertTrue(FormValidator.innerRadiusCm(60.0) > 0.0)
        assertTrue(FormValidator.innerSurfaceMm2(60.0) > 0.0)
    }

    @Test
    fun `describe code and batch estimate keep every result`() {
        assertEquals("入参合法", host.describeCode(FormErrorCode.OK))
        assertEquals("壁厚超过上限", host.describeCode(FormErrorCode.WALL_HIGH))
        val batch = host.estimateAll(listOf(validInput(), FormInput(-1.0, 1.0, 1.0)))
        assertEquals(2, batch.size)
        assertTrue(batch[0].ok)
        assertFalse(batch[1].ok)
    }

    @Test
    fun `stats histogram tally and clay per hole`() {
        val results = listOf(
            host.estimate(validInput()),
            host.estimate(FormInput(120.0, 3.0, 20.0)),
            host.estimate(FormInput(-1.0, 1.0, 1.0))
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(2, summary.validCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(1, summary.errorTally[FormErrorCode.VOLUME_LOW])
        assertTrue(summary.holeHistogram.containsKey(0))
        assertTrue(summary.holeHistogram.containsKey(FormBounds.MAX_HOLES))
        assertTrue(summary.totalClayGrams > 0.0)
        assertEquals(0.0, stats.clayPerHole(results[2]), 1e-9)
        assertTrue(stats.clayPerHole(results[0]) > 0.0)
    }
}
