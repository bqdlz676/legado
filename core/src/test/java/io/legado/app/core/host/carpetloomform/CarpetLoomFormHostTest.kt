package io.legado.app.core.host.carpetloomform

import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_NAN
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_NEGATIVE
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.OK
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_OUT_OF_RANGE
import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.ERR_ZERO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CarpetLoomFormHost 单元测试：正常换算、边界 0/1/极大/NaN、非法入参、
 * 幂等、空态统计、单调性。JUnit4。
 */
class CarpetLoomFormHostTest {

    private val host = CarpetLoomFormHost()
    private val stats = CarpetLoomFormStats()

    private fun validInput() = CarpetLoomFormInput(widthM = 2.0, pileHeightMm = 12.0, warpDensityPerM = 500.0)

    /** 正常样本：四项指标均为正，错误码为 OK。 */
    @Test
    fun analyzeValidReturnsPositiveMetrics() {
        val result = host.analyze(validInput())
        assertEquals(OK, result.errorCode)
        assertTrue(result.yieldSqm > 0.0)
        assertTrue(result.yarnWarpLengthM > 0.0)
        assertTrue(result.yarnWeightG > 0.0)
        assertTrue(result.coverageAreaSqm > 0.0)
    }

    /** 单幅产量：幅宽乘固定匹长 3.0 米。 */
    @Test
    fun yieldEqualsWidthTimesPieceLength() {
        val result = host.analyze(validInput())
        assertEquals(2.0 * 3.0, result.yieldSqm, 1.0e-9)
    }

    /** 用线总重为正且随线长折算，不出现负值。 */
    @Test
    fun yarnWeightIsPositiveAndFinite() {
        val result = host.analyze(validInput())
        assertTrue(result.yarnWeightG.isFinite())
        assertTrue(result.yarnWeightG > 0.0)
    }

    /** 铺设净面积：产量乘以有效利用率 0.92。 */
    @Test
    fun coverageEqualsYieldTimesUsableRatio() {
        val result = host.analyze(validInput())
        assertEquals(result.yieldSqm * 0.92, result.coverageAreaSqm, 1.0e-9)
    }

    /** 幅宽为零：判 ERR_ZERO，兜底指标为零。 */
    @Test
    fun zeroWidthReturnsZeroCode() {
        val result = host.analyze(CarpetLoomFormInput(0.0, 12.0, 500.0))
        assertEquals(ERR_ZERO, result.errorCode)
        assertEquals(0.0, result.yieldSqm, 1.0e-9)
    }

    /** 经密为零：判 ERR_ZERO。 */
    @Test
    fun zeroDensityReturnsZeroCode() {
        val result = host.analyze(CarpetLoomFormInput(2.0, 12.0, 0.0))
        assertEquals(ERR_ZERO, result.errorCode)
    }

    /** 幅宽为负：判 ERR_NEGATIVE。 */
    @Test
    fun negativeWidthReturnsNegativeCode() {
        val result = host.analyze(CarpetLoomFormInput(-1.0, 12.0, 500.0))
        assertEquals(ERR_NEGATIVE, result.errorCode)
    }

    /** 绒高为负：同样判 ERR_NEGATIVE。 */
    @Test
    fun negativeHeightReturnsNegativeCode() {
        val result = host.analyze(CarpetLoomFormInput(2.0, -3.0, 500.0))
        assertEquals(ERR_NEGATIVE, result.errorCode)
    }

    /** 幅宽 NaN：最先判 ERR_NAN，不落入负值或零值分支。 */
    @Test
    fun nanWidthReturnsNanCode() {
        val result = host.analyze(CarpetLoomFormInput(Double.NaN, 12.0, 500.0))
        assertEquals(ERR_NAN, result.errorCode)
    }

    /** 幅宽超上限：判 ERR_OUT_OF_RANGE。 */
    @Test
    fun oversizeWidthReturnsOutOfRange() {
        val result = host.analyze(CarpetLoomFormInput(12.0, 12.0, 500.0))
        assertEquals(ERR_OUT_OF_RANGE, result.errorCode)
    }

    /** 经密超上限：判 ERR_OUT_OF_RANGE。 */
    @Test
    fun oversizeDensityReturnsOutOfRange() {
        val result = host.analyze(CarpetLoomFormInput(2.0, 12.0, 3000.0))
        assertEquals(ERR_OUT_OF_RANGE, result.errorCode)
    }

    /** 越界兜底结果：字段全有限、无 NaN，不保留非法值。 */
    @Test
    fun fallbackResultContainsNoNaN() {
        val result = host.analyze(CarpetLoomFormInput(Double.NaN, Double.NaN, Double.NaN))
        assertFalse(result.yieldSqm.isNaN())
        assertFalse(result.yarnWeightG.isNaN())
        assertTrue(result.coverageAreaSqm.isFinite())
    }

    /** 幂等：同一输入连算两次，结果逐项相等。 */
    @Test
    fun analyzeIsIdempotent() {
        val first = host.analyze(validInput())
        val second = host.analyze(validInput())
        assertEquals(first.yieldSqm, second.yieldSqm, 1.0e-12)
        assertEquals(first.yarnWeightG, second.yarnWeightG, 1.0e-12)
        assertEquals(first.coverageAreaSqm, second.coverageAreaSqm, 1.0e-12)
    }

    /** 空态统计：空列表返回全零，不抛异常。 */
    @Test
    fun statsEmptyBatchIsZero() {
        val batch = stats.summarize(emptyList())
        assertEquals(0, batch.sampleCount)
        assertEquals(0, batch.validCount)
        assertEquals(0, batch.errorCount)
        assertEquals(0.0, batch.meanYieldSqm, 1.0e-12)
    }

    /** 混合样本：有效与越界分别计数，错误条不进均值。 */
    @Test
    fun statsMixedCountsValidAndError() {
        val inputs = listOf(
            validInput(),
            CarpetLoomFormInput(0.0, 12.0, 500.0),
            CarpetLoomFormInput(2.0, 12.0, 0.0)
        )
        val batch = stats.summarize(inputs)
        assertEquals(3, batch.sampleCount)
        assertEquals(1, batch.validCount)
        assertEquals(2, batch.errorCount)
    }

    /** 单调性：经密越高，用线总重越大。 */
    @Test
    fun weightGrowsWithDensity() {
        val low = host.analyze(CarpetLoomFormInput(2.0, 12.0, 200.0))
        val high = host.analyze(CarpetLoomFormInput(2.0, 12.0, 800.0))
        assertTrue(high.yarnWeightG > low.yarnWeightG)
    }

    /** 单位幅宽 1.0 米为合法下界口径：产量等于匹长 3.0 平米。 */
    @Test
    fun unitWidthIsValid() {
        val result = host.analyze(CarpetLoomFormInput(1.0, 12.0, 500.0))
        assertEquals(OK, result.errorCode)
        assertEquals(3.0, result.yieldSqm, 1.0e-9)
    }

    /** 净铺面积不超过产量本身。 */
    @Test
    fun CoverageNeverExceedsYield() {
        val result = host.analyze(validInput())
        assertTrue(result.coverageAreaSqm <= result.yieldSqm)
    }

    /** 错误码文案：在册码逐条对照，未知码归「未知错误」。 */
    @Test
    fun errorMessageMapsEveryCode() {
        assertEquals("有效", host.errorMessage(OK))
        assertEquals("含非数值参数", host.errorMessage(ERR_NAN))
        assertEquals("存在负值参数", host.errorMessage(ERR_NEGATIVE))
        assertEquals("幅宽或经密为零", host.errorMessage(ERR_ZERO))
        assertEquals("参数超出可织范围", host.errorMessage(ERR_OUT_OF_RANGE))
        assertEquals("未知错误", host.errorMessage(99))
    }
}
