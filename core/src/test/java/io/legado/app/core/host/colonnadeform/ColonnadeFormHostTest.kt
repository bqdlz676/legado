package io.legado.app.core.host.colonnadeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 廊院形制折算测试：覆盖正常折算、边界（0/1/极大/NaN）、非法入参、幂等、空态与等值归属。
 */
class ColonnadeFormHostTest {

    private val host = ColonnadeFormHost()

    /** 正常输入：通长等于柱距乘开间数 */
    @Test
    fun analyze_normal_totalLength() {
        val result = host.analyzeRaw(3.0, 5, 0.45)
        assertEquals(FormCode.OK, result.code)
        assertEquals(15.0, result.totalLength, 1e-9)
    }

    /** 正常输入：柱网比等于开间数除以柱距 */
    @Test
    fun analyze_normal_gridRatio() {
        val result = host.analyzeRaw(3.0, 5, 0.45)
        assertEquals(5.0 / 3.0, result.gridRatio, 1e-9)
    }

    /** 正常输入：台阶步数按阶高向上取整，0.20 米折两步 */
    @Test
    fun analyze_normal_stepCount_roundUp() {
        val result = host.analyzeRaw(3.0, 5, 0.20)
        assertEquals(2, result.stepCount)
    }

    /** 边界：台基高为零时踏步为零，不出阶 */
    @Test
    fun height_zero_stepCount_zero() {
        val result = host.analyzeRaw(3.0, 4, 0.0)
        assertEquals(FormCode.OK, result.code)
        assertEquals(0, result.stepCount)
    }

    /** 非法入参：柱距为零落在下限之外，返回柱距错误码 */
    @Test
    fun spacing_zero_error() {
        val result = host.analyzeRaw(0.0, 4, 0.3)
        assertEquals(FormCode.ERR_SPACING, result.code)
    }

    /** 非法入参：负柱距视为残损数据，返回柱距错误码 */
    @Test
    fun spacing_negative_error() {
        val result = host.analyzeRaw(-2.0, 4, 0.3)
        assertEquals(FormCode.ERR_SPACING, result.code)
    }

    /** 边界：开间数为零不构成跨间，返回开间错误码 */
    @Test
    fun bays_zero_error() {
        val result = host.analyzeRaw(3.0, 0, 0.3)
        assertEquals(FormCode.ERR_BAYS, result.code)
    }

    /** 非法入参：负开间数返回开间错误码 */
    @Test
    fun bays_negative_error() {
        val result = host.analyzeRaw(3.0, -3, 0.3)
        assertEquals(FormCode.ERR_BAYS, result.code)
    }

    /** 非法入参：负台基高返回高度错误码 */
    @Test
    fun height_negative_error() {
        val result = host.analyzeRaw(3.0, 4, -0.5)
        assertEquals(FormCode.ERR_HEIGHT, result.code)
    }

    /** 边界：参数全 NaN 返回非数错误码，不抛异常 */
    @Test
    fun all_nan_error() {
        val result = host.analyzeRaw(Double.NaN, 2, Double.NaN)
        assertEquals(FormCode.ERR_NAN_INPUT, result.code)
    }

    /** 边界：极巨柱距越出廊庑尺度上限，返回柱距错误码 */
    @Test
    fun huge_spacing_outOfRange() {
        val result = host.analyzeRaw(25.0, 4, 0.3)
        assertEquals(FormCode.ERR_SPACING, result.code)
    }

    /** 非法结果必须是确定对象：非 null，数值字段回零 */
    @Test
    fun invalid_result_not_null_and_zeroed() {
        val result = host.analyzeRaw(0.0, 0, -1.0)
        assertNotNull(result)
        assertEquals(0.0, result.totalLength, 1e-9)
        assertEquals(0.0, result.gridRatio, 1e-9)
        assertEquals(0, result.stepCount)
    }

    /** 幂等：同一输入连续折算两次，结论码与数值完全一致 */
    @Test
    fun analyze_idempotent() {
        val first = host.analyzeRaw(3.2, 6, 0.6)
        val second = host.analyzeRaw(3.2, 6, 0.6)
        assertEquals(first.code, second.code)
        assertEquals(first.totalLength, second.totalLength, 1e-9)
        assertEquals(first.gridRatio, second.gridRatio, 1e-9)
        assertEquals(first.stepCount, second.stepCount)
    }

    /** 边界：单开间为合法最小跨间数 */
    @Test
    fun single_bay_valid() {
        val result = host.analyzeRaw(3.0, 1, 0.15)
        assertEquals(FormCode.OK, result.code)
        assertEquals(1, result.stepCount)
    }

    /** 边界：柱距与台基高贴上限取值仍判合法 */
    @Test
    fun spacing_at_upper_bound_valid() {
        val result = host.analyzeRaw(MAX_SPACING, MAX_BAYS, MAX_HEIGHT)
        assertEquals(FormCode.OK, result.code)
    }

    /** 汇总：合法与非法条目分别计数，错误分布命中对应码 */
    @Test
    fun stats_valid_invalid_count() {
        val results = listOf(
            host.analyzeRaw(3.0, 5, 0.4),
            host.analyzeRaw(3.0, 4, 0.3),
            host.analyzeRaw(0.0, 4, 0.3)
        )
        val stats = ColonnadeFormStats().summarize(results)
        assertEquals(3, stats.sourceCount)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.breakdown.any { it.code == FormCode.ERR_SPACING && it.count == 1 })
    }

    /** 空态：空批次汇总返回全零对象，不抛异常 */
    @Test
    fun stats_empty_batch() {
        val stats = ColonnadeFormStats().summarize(emptyList())
        assertEquals(0, stats.sourceCount)
        assertEquals(0.0, stats.meanLength, 1e-9)
        assertEquals(0.0, stats.validRatio, 1e-9)
    }

    /** 疏密判读：低柱网比归入疏朗柱网 */
    @Test
    fun ratio_label_sparse() {
        val result = host.analyzeRaw(8.0, 1, 0.3)
        // 档位标签取 DensityBand 枚举文案「疏朗」，不带「柱网」后缀（ColonnadeFormModel:93-99；Host:96）
        assertEquals("疏朗", host.ratioLabel(result))
        assertFalse(host.isUsable(host.analyzeRaw(0.0, 1, 0.3)))
    }
}
