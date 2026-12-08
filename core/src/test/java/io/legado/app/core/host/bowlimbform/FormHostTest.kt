package io.legado.app.core.host.bowlimbform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * form 包测试：正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、统计口径。
 */
class FormHostTest {

    private val host = FormHost()
    private val stats = FormStats()

    /** 合法形制：三项数值都应出，结果码为 OK */
    @Test
    fun evaluate_normal_returnsOkAndPositive() {
        val result = host.evaluate(FormInput(70.0, 5.0, 65.0))
        assertEquals(FormCode.OK, result.code)
        assertTrue(result.tensionKgf > 0.0)
        assertTrue(result.storedEnergyJ > 0.0)
        assertTrue(result.effectiveRangeM > 0.0)
    }

    /** 弓臂短于下限：判越界，数值回零，不抛异常 */
    @Test
    fun limb_belowMin_returnsLimbOutOfRange() {
        val result = host.evaluate(FormInput(30.0, 5.0, 65.0))
        assertEquals(FormCode.LIMB_OUT_OF_RANGE, result.code)
        assertEquals(0.0, result.tensionKgf, 1e-9)
    }

    /** 弓臂长于上限：判越界 */
    @Test
    fun limb_aboveMax_returnsLimbOutOfRange() {
        val result = host.evaluate(FormInput(200.0, 5.0, 65.0))
        assertEquals(FormCode.LIMB_OUT_OF_RANGE, result.code)
    }

    /** 弓臂恰为下限：闭区间，应判合法 */
    @Test
    fun limb_atMinBoundary_isAccepted() {
        val result = host.evaluate(FormInput(FormSpec.LIMB_MIN_CM, 5.0, 40.0))
        assertEquals(FormCode.OK, result.code)
    }

    /** 弓臂恰为上限：闭区间，应判合法 */
    @Test
    fun limb_atMaxBoundary_isAccepted() {
        val result = host.evaluate(FormInput(FormSpec.LIMB_MAX_CM, 5.0, 150.0))
        assertEquals(FormCode.OK, result.code)
    }

    /** 反曲低于下限：判反曲非法 */
    @Test
    fun reflex_belowMin_returnsReflexInvalid() {
        val result = host.evaluate(FormInput(70.0, -20.0, 65.0))
        assertEquals(FormCode.REFLEX_INVALID, result.code)
    }

    /** 反曲高于上限：判反曲非法 */
    @Test
    fun reflex_aboveMax_returnsReflexInvalid() {
        val result = host.evaluate(FormInput(70.0, 60.0, 65.0))
        assertEquals(FormCode.REFLEX_INVALID, result.code)
    }

    /** 弦长过短：判弦长越界 */
    @Test
    fun string_belowMin_returnsStringOutOfRange() {
        val result = host.evaluate(FormInput(70.0, 5.0, 20.0))
        assertEquals(FormCode.STRING_OUT_OF_RANGE, result.code)
    }

    /** 弦长过长：判弦长越界 */
    @Test
    fun string_aboveMax_returnsStringOutOfRange() {
        val result = host.evaluate(FormInput(70.0, 5.0, 180.0))
        assertEquals(FormCode.STRING_OUT_OF_RANGE, result.code)
    }

    /** 入参含 NaN：判 INPUT_NAN，不参与区间比较 */
    @Test
    fun input_withNaN_returnsNanCode() {
        val result = host.evaluate(FormInput(Double.NaN, 5.0, 65.0))
        assertEquals(FormCode.INPUT_NAN, result.code)
    }

    /** 入参含正无穷：判 INPUT_INFINITE */
    @Test
    fun input_withInfinite_returnsInfiniteCode() {
        val result = host.evaluate(FormInput(70.0, Double.POSITIVE_INFINITY, 65.0))
        assertEquals(FormCode.INPUT_INFINITE, result.code)
    }

    /** 幂等：同一入参连算两次，结果逐项相等 */
    @Test
    fun evaluate_isIdempotent() {
        val input = FormInput(72.0, 4.0, 66.0)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first, second)
    }

    /** 空台账：批量返回空列表，统计汇总为零值 */
    @Test
    fun batch_empty_returnsEmptyAndZeroSummary() {
        val batch = host.evaluateBatch(emptyList())
        assertTrue(batch.isEmpty())
        val summary = stats.summarize(batch)
        assertEquals(0, summary.successCount)
        assertEquals(0.0, summary.successRate, 1e-9)
    }

    /** 零弓臂：非法入参，落弓臂越界码 */
    @Test
    fun limb_zero_isRejectedAsOutOfRange() {
        val result = host.evaluate(FormInput(0.0, 5.0, 65.0))
        assertEquals(FormCode.LIMB_OUT_OF_RANGE, result.code)
    }

    /** 1 厘米弓臂：极微输入，仍越界兜底，不崩 */
    @Test
    fun limb_oneCentimeter_isRejected() {
        val result = host.evaluate(FormInput(1.0, 5.0, 65.0))
        assertEquals(FormCode.LIMB_OUT_OF_RANGE, result.code)
    }

    /** 射程封顶：即便合法区间内张力偏大，射程也不超器物上限 */
    @Test
    fun range_neverExceedsMaxBound() {
        val result = host.evaluate(FormInput(180.0, 50.0, 160.0))
        assertTrue(result.effectiveRangeM <= FormSpec.RANGE_MAX_M)
    }

    /** 失败码分布：越界条目按码归类计数 */
    @Test
    fun failureBreakdown_countsByCode() {
        val results = host.evaluateBatch(
            listOf(
                FormInput(30.0, 5.0, 65.0),
                FormInput(70.0, 60.0, 65.0),
                FormInput(70.0, 5.0, 20.0)
            )
        )
        val breakdown = stats.failureBreakdown(results)
        assertEquals(1, breakdown[FormCode.LIMB_OUT_OF_RANGE])
        assertEquals(1, breakdown[FormCode.REFLEX_INVALID])
        assertEquals(1, breakdown[FormCode.STRING_OUT_OF_RANGE])
    }

    /** 张力榜单：成功条目按张力降序，失败条目不入榜 */
    @Test
    fun tensionRanking_ordersDescendingAndSkipsFailures() {
        val results = host.evaluateBatch(
            listOf(
                FormInput(70.0, 5.0, 65.0),
                FormInput(120.0, 10.0, 100.0),
                FormInput(0.0, 5.0, 65.0)
            )
        )
        val ranking = stats.tensionRanking(results)
        assertEquals(2, ranking.size)
        assertTrue(ranking[0].tensionKgf >= ranking[1].tensionKgf)
    }

    @Test
    fun batchSuccessRate_emptyAndMixed() {
        assertEquals(0.0, host.batchSuccessRate(emptyList()), 1e-9)
        val mixed = host.evaluateBatch(
            listOf(
                FormInput(70.0, 5.0, 65.0),
                FormInput(30.0, 5.0, 65.0),
                FormInput(70.0, 60.0, 65.0)
            )
        )
        assertEquals(0.333, host.batchSuccessRate(mixed), 1e-3)
    }

    @Test
    fun chordRatio_zeroLimbAndNormal() {
        assertEquals(0.0, host.chordRatio(FormInput(0.0, 5.0, 65.0)), 1e-9)
        assertEquals(0.929, host.chordRatio(FormInput(70.0, 5.0, 65.0)), 1e-3)
    }

    @Test
    fun tensionPerCm_zeroLimbReturnsZero() {
        assertEquals(0.0, host.tensionPerCm(FormInput(0.0, 5.0, 65.0)), 1e-9)
    }

    @Test
    fun inspect_reportsThreeChecksForGoodAndBad() {
        val good = host.inspect(FormInput(70.0, 5.0, 65.0))
        assertEquals(3, good.size)
        assertTrue(good.all { it.ok })
        val bad = host.inspect(FormInput(0.0, 5.0, 65.0))
        assertEquals(FormCode.LIMB_OUT_OF_RANGE, host.evaluate(FormInput(0.0, 5.0, 65.0)).code)
        assertFalse(bad[0].ok)
    }

    @Test
    fun summarizeSingleSuccessKeepsAverages() {
        val results = host.evaluateBatch(listOf(FormInput(70.0, 5.0, 65.0)))
        val summary = stats.summarize(results)
        assertEquals(1, summary.successCount)
        assertEquals(0, summary.failureCount)
        assertTrue(summary.avgTensionKgf > 0.0)
        assertTrue(summary.maxRangeM > 0.0)
        assertEquals(1.0, summary.successRate, 1e-9)
    }
}
