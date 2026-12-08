package io.legado.app.core.host.bucketstaveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 桶身形制 Host/Stats 验收：覆盖正常、边界、非法入参、幂等、空态与统计派生。 */
class BucketStaveFormHostTest {

    private val host = BucketFormHost()
    private val stats = BucketFormStats()

    @Test
    fun `正常桶形制成立且错误码为 OK`() {
        val result = host.evaluate(BucketFormInput(30.0, 26.0, 40.0))
        assertEquals(BucketFormCode.OK, result.errorCode)
        assertTrue(result.capacityLiter > 0.0)
    }

    @Test
    fun `板条数不低于三块下限`() {
        val result = host.evaluate(BucketFormInput(30.0, 26.0, 40.0))
        assertTrue(result.staveCount >= BucketFormLimits.MIN_STAVE_COUNT)
    }

    @Test
    fun `上宽下窄时上口弧长大于下口弧长`() {
        val result = host.evaluate(BucketFormInput(30.0, 26.0, 40.0))
        assertTrue(result.topArcLength > result.bottomArcLength)
    }

    @Test
    fun `顶口径为 NaN 落有限性码且不抛异常`() {
        val result = host.evaluate(BucketFormInput(Double.NaN, 26.0, 40.0))
        assertEquals(BucketFormCode.ERR_TOP_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `底径为 NaN 落有限性码`() {
        val result = host.evaluate(BucketFormInput(30.0, Double.NaN, 40.0))
        assertEquals(BucketFormCode.ERR_BOTTOM_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `桶高为 NaN 落有限性码`() {
        val result = host.evaluate(BucketFormInput(30.0, 26.0, Double.NaN))
        assertEquals(BucketFormCode.ERR_HEIGHT_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `口径超上限落超上限码`() {
        val result = host.evaluate(BucketFormInput(400.0, 26.0, 40.0))
        assertEquals(BucketFormCode.ERR_OVER_LIMIT, result.errorCode)
    }

    @Test
    fun `高度超上限落超上限码`() {
        val result = host.evaluate(BucketFormInput(30.0, 26.0, 500.0))
        assertEquals(BucketFormCode.ERR_OVER_LIMIT, result.errorCode)
    }

    @Test
    fun `口径低于下限落低于下限码`() {
        val result = host.evaluate(BucketFormInput(0.2, 0.2, 40.0))
        assertEquals(BucketFormCode.ERR_UNDER_LIMIT, result.errorCode)
    }

    @Test
    fun `口小底大倒挂落形制码`() {
        val result = host.evaluate(BucketFormInput(20.0, 26.0, 40.0))
        assertEquals(BucketFormCode.ERR_INVERTED_TAPER, result.errorCode)
    }

    @Test
    fun `零桶高落低于下限码`() {
        val result = host.evaluate(BucketFormInput(30.0, 26.0, 0.0))
        assertEquals(BucketFormCode.ERR_UNDER_LIMIT, result.errorCode)
    }

    @Test
    fun `同一入参两次计算结果幂等相等`() {
        val input = BucketFormInput(32.0, 28.0, 45.0)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first, second)
    }

    @Test
    fun `非法入参数值字段回退安全默认不出现 NaN`() {
        val result = host.evaluate(BucketFormInput(Double.NaN, Double.NaN, Double.NaN))
        assertTrue(result.capacityLiter.isNaN().not())
        assertTrue(result.topArcLength.isNaN().not())
        assertTrue(result.message.isNotEmpty())
    }

    @Test
    fun `合法摘要标记有效且平均口径正确`() {
        val input = BucketFormInput(30.0, 26.0, 40.0)
        val result = host.evaluate(input)
        val summary = stats.summarize(result, input)
        assertTrue(summary.isValid)
        assertEquals(28.0, summary.meanDiameter, 1e-9)
    }

    @Test
    fun `非法摘要标记无效且派生量回退零`() {
        val input = BucketFormInput(0.2, 0.2, 40.0)
        val result = host.evaluate(input)
        val summary = stats.summarize(result, input)
        assertTrue(summary.isValid.not())
        assertEquals(0.0, summary.diameterHeightRatio, 1e-9)
    }

    @Test
    fun `批量汇总区分成立与拒收数量`() {
        val valid = host.evaluate(BucketFormInput(30.0, 26.0, 40.0))
        val invalid = host.evaluate(BucketFormInput(400.0, 26.0, 40.0))
        val batch = stats.batchSummary(listOf(valid, invalid, valid))
        assertEquals(3, batch.totalCount)
        assertEquals(2, batch.validCount)
        assertTrue(batch.averageCapacityLiter > 0.0)
    }

    @Test
    fun `极小口径桶板条数仍受三块下限保护`() {
        val result = host.evaluate(BucketFormInput(1.0, 1.0, 1.0))
        assertEquals(BucketFormCode.OK, result.errorCode)
        assertTrue(result.staveCount >= BucketFormLimits.MIN_STAVE_COUNT)
    }

    // 手算：上限判定为 `> MAX`，300.0 不大于上限，含边界；顶径≥底径、有限，落 OK。
    @Test
    fun `三径恰为上限三百落合法`() {
        val result = host.evaluate(BucketFormInput(300.0, 280.0, 300.0))
        assertEquals(BucketFormCode.OK, result.errorCode)
    }

    // 手算：紧邻上限第一值 300.1 大于 MAX_DIAMETER_CM，归 ERR_OVER_LIMIT。
    @Test
    fun `紧邻上限第一值三百点一超上限`() {
        val result = host.evaluate(BucketFormInput(300.1, 26.0, 40.0))
        assertEquals(BucketFormCode.ERR_OVER_LIMIT, result.errorCode)
    }

    // 手算：倒挂判定为 `top < bottom`，顶底径相等不命中，直桶形制成立。
    @Test
    fun `顶底径相等仍成立`() {
        val result = host.evaluate(BucketFormInput(26.0, 26.0, 40.0))
        assertEquals(BucketFormCode.OK, result.errorCode)
    }

    // 手算：isFinite 对 +Inf 判 false，顶口径落 ERR_TOP_NOT_FINITE，不进入量程判定。
    @Test
    fun `顶口径正无穷落有限性码`() {
        val result = host.evaluate(BucketFormInput(Double.POSITIVE_INFINITY, 26.0, 40.0))
        assertEquals(BucketFormCode.ERR_TOP_NOT_FINITE, result.errorCode)
    }
}
