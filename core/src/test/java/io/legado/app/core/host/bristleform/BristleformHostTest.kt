package io.legado.app.core.host.bristleform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔锋形态层测试：覆盖正常推算、0/1/极大/NaN 边界、非法入参、幂等与空态统计。
 * 断言只依赖模型常量与纯函数结果，不碰平台环境。
 */
class BristleformHostTest {

    private val host = BristleformHost()
    private val stats = BristleformStats()

    /** 常规兼毫输入：裁决成功，错误码为 OK。 */
    @Test
    fun `normal input returns ok code`() {
        val result = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        assertEquals(BristleformCode.OK, result.errorCode)
    }

    /** 出墨斜率为正：墨量沿锋长摊薄后再乘截面系数，常规笔锋斜率大于零。 */
    @Test
    fun `slope is positive for normal brush`() {
        val result = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        assertTrue(result.inkFlowSlope > 0.0)
    }

    /** 可写字数按每字耗墨定标取整：15mg 除以 0.15mg 每字得 100 字。 */
    @Test
    fun `writable chars floor by ink budget`() {
        val result = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        assertEquals(100, result.writableChars)
    }

    /** 锋尖衰减被夹在 0 到 1 之间，不允许越界外溢。 */
    @Test
    fun `decay stays within zero one`() {
        val result = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        assertTrue(result.tipDecay >= 0.0 && result.tipDecay <= 1.0)
    }

    /** 锋长下界 2.0mm 合法：贴着下界仍归正常。 */
    @Test
    fun `minimum length accepted`() {
        val result = host.evaluate(BristleformInput(2.0, 2.0, 15.0))
        assertEquals(BristleformCode.OK, result.errorCode)
    }

    /** 锋长上界 80.0mm 合法：贴着上界仍归正常。 */
    @Test
    fun `maximum length accepted`() {
        val result = host.evaluate(BristleformInput(80.0, 2.0, 15.0))
        assertEquals(BristleformCode.OK, result.errorCode)
    }

    /** 锋长短于下界：归长度越界错误码，不抛异常。 */
    @Test
    fun `length below min returns length error`() {
        val result = host.evaluate(BristleformInput(1.0, 2.0, 15.0))
        assertEquals(BristleformCode.ERR_LENGTH, result.errorCode)
    }

    /** 锋径细于下界：归锋径越界错误码。 */
    @Test
    fun `diameter below min returns diameter error`() {
        val result = host.evaluate(BristleformInput(25.0, 0.05, 15.0))
        assertEquals(BristleformCode.ERR_DIAMETER, result.errorCode)
    }

    /** 含墨量低于下界：归墨量越界错误码。 */
    @Test
    fun `ink below min returns ink error`() {
        val result = host.evaluate(BristleformInput(25.0, 2.0, 0.05))
        assertEquals(BristleformCode.ERR_INK, result.errorCode)
    }

    /** 长度为 NaN：归非有限错误码，不在算式里传播 NaN。 */
    @Test
    fun `nan length returns nonfinite error`() {
        val result = host.evaluate(BristleformInput(Double.NaN, 2.0, 15.0))
        assertEquals(BristleformCode.ERR_NONFINITE, result.errorCode)
    }

    /** 极巨长度：超出上界归长度越界，不产生无穷大斜率。 */
    @Test
    fun `extreme huge length rejected`() {
        val result = host.evaluate(BristleformInput(1e15, 2.0, 15.0))
        assertEquals(BristleformCode.ERR_LENGTH, result.errorCode)
    }

    /** 极微长度：低于下界同样归长度越界。 */
    @Test
    fun `extreme micro length rejected`() {
        val result = host.evaluate(BristleformInput(1e-15, 2.0, 15.0))
        assertEquals(BristleformCode.ERR_LENGTH, result.errorCode)
    }

    /** 非法路径回落零值：斜率、字数、衰减均为定标零值，字段不为 null。 */
    @Test
    fun `invalid result falls back to zero values`() {
        val result = host.evaluate(BristleformInput(1.0, 2.0, 15.0))
        assertEquals(0.0, result.inkFlowSlope, 1e-9)
        assertEquals(0, result.writableChars)
        assertEquals(0.0, result.tipDecay, 1e-9)
        assertTrue(result.message.isNotEmpty())
    }

    /** 幂等：同一输入裁决两次结果相等，裁决器无可变状态。 */
    @Test
    fun `evaluate is idempotent`() {
        val input = BristleformInput(25.0, 2.0, 15.0)
        assertEquals(host.evaluate(input), host.evaluate(input))
    }

    /** 空态统计：空列表返回零计数报告，不抛空指针。 */
    @Test
    fun `stats empty list returns zero report`() {
        val report = stats.summarize(emptyList())
        assertEquals(0, report.sampleCount)
        assertEquals(0, report.totalChars)
        assertEquals(0.0, report.avgSlope, 1e-9)
    }

    /** 批量统计：总字数等于逐条字数之和，成功与失败条数对齐。 */
    @Test
    fun `stats batch totals are consistent`() {
        val ok = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        val bad = host.evaluate(BristleformInput(1.0, 2.0, 15.0))
        val report = stats.summarize(listOf(ok, bad))
        assertEquals(2, report.sampleCount)
        assertEquals(1, report.okCount)
        assertEquals(1, report.errorCount)
        assertEquals(100, report.totalChars)
    }

    @Test
    fun `residual ink keeps leftover after floor`() {
        val one = host.evaluate(BristleformInput(25.0, 2.0, 0.2))
        assertEquals(1, one.writableChars)
        assertEquals(0.05, one.residualInkMg, 1e-9)
        val full = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        assertEquals(0.0, full.residualInkMg, 1e-9)
    }

    @Test
    fun `aspectRatio guards zero diameter`() {
        assertEquals(12.5, host.aspectRatioOf(BristleformInput(25.0, 2.0, 15.0)), 1e-9)
        assertEquals(0.0, host.aspectRatioOf(BristleformInput(25.0, 0.0, 15.0)), 1e-9)
    }

    @Test
    fun `canWriteOneChar threshold`() {
        assertTrue(host.canWriteOneChar(BristleformInput(25.0, 2.0, 0.15)))
        assertFalse(host.canWriteOneChar(BristleformInput(25.0, 2.0, 0.1)))
    }

    @Test
    fun `length class falls in three bands`() {
        assertEquals(BristleformLengthClass.SHORT, host.lengthClassOf(10.0))
        assertEquals(BristleformLengthClass.MEDIUM, host.lengthClassOf(25.0))
        assertEquals(BristleformLengthClass.LONG, host.lengthClassOf(40.0))
    }

    @Test
    fun `diameter class falls in three bands`() {
        assertEquals(BristleformDiameterClass.FINE, host.diameterClassOf(1.0))
        assertEquals(BristleformDiameterClass.NORMAL, host.diameterClassOf(2.0))
        assertEquals(BristleformDiameterClass.COARSE, host.diameterClassOf(4.0))
    }

    @Test
    fun `wear stage falls in three bands`() {
        assertEquals(BristleformWearStage.FIRM, host.wearStageOf(0.2))
        assertEquals(BristleformWearStage.BALANCED, host.wearStageOf(0.5))
        assertEquals(BristleformWearStage.WISPY, host.wearStageOf(0.8))
    }

    @Test
    fun `slope band falls in three bands`() {
        assertEquals(BristleformSlopeBand.SLOW, host.slopeBandOf(0.1))
        assertEquals(BristleformSlopeBand.STEADY, host.slopeBandOf(0.5))
        assertEquals(BristleformSlopeBand.RUSH, host.slopeBandOf(1.0))
    }

    @Test
    fun `error ratio mixed and empty`() {
        val ok = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        val bad = host.evaluate(BristleformInput(1.0, 2.0, 15.0))
        assertEquals(0.5, stats.errorRatio(listOf(ok, bad)), 1e-9)
        assertEquals(0.0, stats.errorRatio(emptyList()), 1e-9)
    }

    @Test
    fun `average slope ok only and long brush count`() {
        val ok = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        val bad = host.evaluate(BristleformInput(1.0, 2.0, 15.0))
        assertEquals(0.6, stats.averageSlope(listOf(ok, bad)), 1e-9)
        val long = host.evaluate(BristleformInput(40.0, 2.0, 15.0))
        assertEquals(1, stats.longBrushCount(listOf(ok, long)))
    }

    @Test
    fun `describe ok result carries char count`() {
        val ok = host.evaluate(BristleformInput(25.0, 2.0, 15.0))
        assertTrue(host.describe(ok).contains("可写100字"))
    }
}
