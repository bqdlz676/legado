package io.legado.app.core.host.fringeblank

import io.legado.app.core.host.fringeblank.FringeBlankCode.RECOVERED
import io.legado.app.core.host.fringeblank.FringeBlankKind.ALL_NAN
import io.legado.app.core.host.fringeblank.FringeBlankKind.EMPTY_WIDTH
import io.legado.app.core.host.fringeblank.FringeBlankKind.NEGATIVE_HEIGHT
import io.legado.app.core.host.fringeblank.FringeBlankKind.OVERSIZE
import io.legado.app.core.host.fringeblank.FringeBlankKind.UNDERSIZE
import io.legado.app.core.host.fringeblank.FringeBlankKind.ZERO_DENSITY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FringeBlankHost 单元测试：六种兜底口径、有限值约束、非空、幂等、
 * 空态归集、类别计数、恢复计数、未知类别。JUnit4。
 */
class FringeBlankHostTest {

    private val host = FringeBlankHost()
    private val stats = FringeBlankStats()

    /** 空机幅：幅宽归一到默认 1.2 米，处置码为已恢复。 */
    @Test
    fun emptyWidthRecoversToDefault() {
        val result = host.resolve(FringeBlankInput(EMPTY_WIDTH, 0.0, 12.0, 400.0))
        assertEquals(EMPTY_WIDTH, result.kind)
        assertEquals(1.2, result.normalizedWidthM, 1.0e-9)
        assertEquals(RECOVERED, result.fallbackCode)
    }

    /** 零经密：密度归一到默认 400 根/米。 */
    @Test
    fun zeroDensityRecoversToDefault() {
        val result = host.resolve(FringeBlankInput(ZERO_DENSITY, 2.0, 12.0, 0.0))
        assertEquals(400.0, result.normalizedDensityPerM, 1.0e-9)
    }

    /** 负绒高：绒高归一到默认 10 毫米，不取绝对值。 */
    @Test
    fun negativeHeightRecoversToDefault() {
        val result = host.resolve(FringeBlankInput(NEGATIVE_HEIGHT, 2.0, -6.0, 400.0))
        assertEquals(10.0, result.normalizedHeightMm, 1.0e-9)
    }

    /** 参数全 NaN：三项全部回到默认口径，不留 NaN。 */
    @Test
    fun allNaNRecoversToDefaults() {
        val result = host.resolve(
            FringeBlankInput(ALL_NAN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(1.2, result.normalizedWidthM, 1.0e-9)
        assertEquals(10.0, result.normalizedHeightMm, 1.0e-9)
        assertEquals(400.0, result.normalizedDensityPerM, 1.0e-9)
    }

    /** 极巨：超上限项钳制到最大值，不保留无穷大。 */
    @Test
    fun oversizeClampedToUpper() {
        val result = host.resolve(
            FringeBlankInput(OVERSIZE, 12.0, 80.0, 3000.0)
        )
        assertEquals(10.0, result.normalizedWidthM, 1.0e-9)
        assertEquals(50.0, result.normalizedHeightMm, 1.0e-9)
        assertEquals(2000.0, result.normalizedDensityPerM, 1.0e-9)
    }

    /** 极微：低于下限项抬到最小值。 */
    @Test
    fun undersizeClampedToLower() {
        val result = host.resolve(
            FringeBlankInput(UNDERSIZE, 0.0001, 0.001, 0.0001)
        )
        assertEquals(0.01, result.normalizedWidthM, 1.0e-9)
        assertEquals(0.1, result.normalizedHeightMm, 1.0e-9)
        assertEquals(1.0, result.normalizedDensityPerM, 1.0e-9)
    }

    /** 兜底结果永不为 null。 */
    @Test
    fun resultIsNeverNull() {
        val result = host.resolve(FringeBlankInput(EMPTY_WIDTH, 0.0, 1.0, 1.0))
        assertNotNull(result)
    }

    /** 极端巨大值（1e308）：有限性兜底生效，返回值有限不抛异常。 */
    @Test
    fun extremeGiantValueRecoversFinite() {
        val result = host.resolve(
            FringeBlankInput(OVERSIZE, 1.0e308, 1.0e308, 1.0e308)
        )
        assertTrue(result.normalizedWidthM.isFinite())
        assertTrue(result.normalizedHeightMm.isFinite())
        assertTrue(result.normalizedDensityPerM.isFinite())
    }

    /** 兜底说明消息非空，写明处置口径。 */
    @Test
    fun messageIsNonEmpty() {
        val result = host.resolve(FringeBlankInput(ZERO_DENSITY, 2.0, 12.0, 0.0))
        assertTrue(result.message.isNotEmpty())
    }

    /** 归一化后三项全部有限，可直接进入后续四则运算。 */
    @Test
    fun normalizedValuesAreFinite() {
        val result = host.resolve(
            FringeBlankInput(ALL_NAN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertTrue(result.normalizedWidthM.isFinite())
        assertTrue(result.normalizedHeightMm.isFinite())
        assertTrue(result.normalizedDensityPerM.isFinite())
    }

    /** 幂等：同一异常输入连兜两次，归一值逐项相等。 */
    @Test
    fun resolveIsIdempotent() {
        val input = FringeBlankInput(OVERSIZE, 12.0, 80.0, 3000.0)
        val first = host.resolve(input)
        val second = host.resolve(input)
        assertEquals(first.normalizedWidthM, second.normalizedWidthM, 1.0e-12)
        assertEquals(first.normalizedHeightMm, second.normalizedHeightMm, 1.0e-12)
        assertEquals(first.normalizedDensityPerM, second.normalizedDensityPerM, 1.0e-12)
    }

    /** 空态归集：全零计数，不抛异常。 */
    @Test
    fun tallyEmptyIsZero() {
        val tally = stats.summarize(emptyList())
        assertEquals(0, tally.totalCount)
        assertEquals(0, tally.recoveredCount)
        assertTrue(tally.kindCounts.all { it == 0 })
    }

    /** 六类归集：每类各一条，对应计数为 1。 */
    @Test
    fun tallyCountsSixKinds() {
        val inputs = listOf(
            FringeBlankInput(EMPTY_WIDTH, 0.0, 12.0, 400.0),
            FringeBlankInput(ZERO_DENSITY, 2.0, 12.0, 0.0),
            FringeBlankInput(NEGATIVE_HEIGHT, 2.0, -6.0, 400.0),
            FringeBlankInput(ALL_NAN, Double.NaN, Double.NaN, Double.NaN),
            FringeBlankInput(OVERSIZE, 12.0, 80.0, 3000.0),
            FringeBlankInput(UNDERSIZE, 0.0001, 0.001, 0.0001)
        )
        val tally = stats.summarize(inputs)
        assertEquals(6, tally.totalCount)
        assertTrue(tally.kindCounts.all { it == 1 })
    }

    /** 恢复计数：六种口径全部恢复，rejected 恒为 0。 */
    @Test
    fun allInputsRecovered() {
        val inputs = listOf(
            FringeBlankInput(EMPTY_WIDTH, 0.0, 12.0, 400.0),
            FringeBlankInput(NEGATIVE_HEIGHT, 2.0, -6.0, 400.0)
        )
        val tally = stats.summarize(inputs)
        assertEquals(2, tally.recoveredCount)
        assertEquals(0, tally.rejectedCount)
    }

    /** 下限边界值 1.0 根/米：处于下限不被再抬升，原样保留。 */
    @Test
    fun lowerLimitOneDensityRecovers() {
        val result = host.resolve(FringeBlankInput(UNDERSIZE, 0.01, 0.1, 1.0))
        assertEquals(1.0, result.normalizedDensityPerM, 1.0e-9)
    }

    /** 未知类别：仍返回全默认安全对象，不抛异常。 */
    @Test
    fun unknownKindRecoversWithDefaults() {
        val result = host.resolve(FringeBlankInput(99, 2.0, 12.0, 400.0))
        assertEquals(RECOVERED, result.fallbackCode)
        assertTrue(result.normalizedWidthM.isFinite())
        assertTrue(result.message.isNotEmpty())
    }

    /** 上限边界值：恰等于上限不被再钳制，原样保留；轻重级别回查。 */
    @Test
    fun upperLimitValuesKeptAndSeverityTagged() {
        val result = host.resolve(FringeBlankInput(OVERSIZE, 10.0, 50.0, 2000.0))
        assertEquals(10.0, result.normalizedWidthM, 1.0e-9)
        assertEquals(50.0, result.normalizedHeightMm, 1.0e-9)
        assertEquals(2000.0, result.normalizedDensityPerM, 1.0e-9)

        val light = host.resolve(FringeBlankInput(EMPTY_WIDTH, 0.0, 12.0, 400.0))
        assertEquals(1, light.severity)
        val severe = host.resolve(FringeBlankInput(NEGATIVE_HEIGHT, 2.0, -6.0, 400.0))
        assertEquals(2, severe.severity)
    }

    /** 批次占比：两类各计，百分比按总量摊分，恢复率为全恢复。 */
    @Test
    fun batchTallyPercentagesAndRecoveryRate() {
        val inputs = listOf(
            FringeBlankInput(EMPTY_WIDTH, 0.0, 12.0, 400.0),
            FringeBlankInput(EMPTY_WIDTH, 0.0, 12.0, 400.0),
            FringeBlankInput(OVERSIZE, 12.0, 80.0, 3000.0)
        )
        val tally = stats.summarize(inputs)
        assertEquals(3, tally.totalCount)
        assertEquals(3, tally.recoveredCount)
        assertEquals(0, tally.rejectedCount)
        assertEquals(1.0, tally.recoveryRate, 1.0e-9)
        assertEquals(listOf(2, 0, 0, 0, 1, 0), tally.kindCounts)
        assertEquals(2.0 / 3.0, tally.kindPercentages[0], 1.0e-9)
        assertEquals(1.0 / 3.0, tally.kindPercentages[4], 1.0e-9)
    }
}
