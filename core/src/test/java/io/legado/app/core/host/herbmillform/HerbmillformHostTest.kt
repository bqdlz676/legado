package io.legado.app.core.host.herbmillform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HerbmillformHost 单测：覆盖正常形制、边界值（0/1/极大/NaN）、非法入参、
 * 幂等、空态与汇总口径。断言只依赖本包模型，不触达其他工艺包。
 */
class HerbmillformHostTest {

    private val host = HerbmillformHost()
    private val stats = HerbmillformStats()

    private fun normalInput() = HerbmillformInput(
        lengthCm = 60.0,
        mouthWidthCm = 12.0,
        rollerDiameterCm = 10.0
    )

    @Test
    fun `正常形制核算成功且错误码为 OK`() {
        val result = host.calculate(normalInput())
        assertTrue(result.success)
        assertEquals(HerbmillformErrorCode.OK, result.errorCode)
    }

    @Test
    fun `正常投料量为正且落在公斤级合理区间`() {
        val result = host.calculate(normalInput())
        assertTrue(result.feedKg > 0.0)
        assertTrue(result.feedKg < 5.0)
    }

    @Test
    fun `正常碾磨接触面积为正`() {
        val result = host.calculate(normalInput())
        assertTrue(result.grindAreaCm2 > 0.0)
    }

    @Test
    fun `正常出粉率钳制在工艺上下限之间`() {
        val result = host.calculate(normalInput())
        assertTrue(result.yieldRate >= HerbmillformLimits.YIELD_MIN)
        assertTrue(result.yieldRate <= HerbmillformLimits.YIELD_MAX)
    }

    @Test
    fun `槽长为零判 LENGTH_INVALID`() {
        val result = host.calculate(HerbmillformInput(0.0, 12.0, 10.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.LENGTH_INVALID, result.errorCode)
    }

    @Test
    fun `槽长为 NaN 判 LENGTH_INVALID 且不抛异常`() {
        val result = host.calculate(HerbmillformInput(Double.NaN, 12.0, 10.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.LENGTH_INVALID, result.errorCode)
    }

    @Test
    fun `槽长超上限判 LENGTH_INVALID`() {
        val result = host.calculate(HerbmillformInput(400.0, 12.0, 10.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.LENGTH_INVALID, result.errorCode)
    }

    @Test
    fun `槽长低于下限判 LENGTH_INVALID`() {
        val result = host.calculate(HerbmillformInput(5.0, 12.0, 2.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.LENGTH_INVALID, result.errorCode)
    }

    @Test
    fun `槽口宽为零判 WIDTH_INVALID`() {
        val result = host.calculate(HerbmillformInput(60.0, 0.0, 10.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.WIDTH_INVALID, result.errorCode)
    }

    @Test
    fun `槽口宽为 NaN 判 WIDTH_INVALID`() {
        val result = host.calculate(HerbmillformInput(60.0, Double.NaN, 10.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.WIDTH_INVALID, result.errorCode)
    }

    @Test
    fun `碾轮径为负判 DIAMETER_INVALID`() {
        val result = host.calculate(HerbmillformInput(60.0, 12.0, -4.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.DIAMETER_INVALID, result.errorCode)
    }

    @Test
    fun `碾轮径为 NaN 判 DIAMETER_INVALID`() {
        val result = host.calculate(HerbmillformInput(60.0, 12.0, Double.NaN))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.DIAMETER_INVALID, result.errorCode)
    }

    @Test
    fun `碾轮径大于槽长判 RATIO_INVALID`() {
        val result = host.calculate(HerbmillformInput(20.0, 12.0, 30.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.RATIO_INVALID, result.errorCode)
    }

    @Test
    fun `碾轮径超上限判 DIAMETER_INVALID`() {
        val result = host.calculate(HerbmillformInput(60.0, 12.0, 50.0))
        assertFalse(result.success)
        assertEquals(HerbmillformErrorCode.DIAMETER_INVALID, result.errorCode)
    }

    @Test
    fun `同一输入两次核算结果幂等相等`() {
        val first = host.calculate(normalInput())
        val second = host.calculate(normalInput())
        assertEquals(first.feedKg, second.feedKg, 1e-9)
        assertEquals(first.grindAreaCm2, second.grindAreaCm2, 1e-9)
        assertEquals(first.yieldRate, second.yieldRate, 1e-9)
    }

    @Test
    fun `失败结果数值字段回落为零且不返回 null`() {
        val result = host.calculate(HerbmillformInput(0.0, 0.0, 0.0))
        assertFalse(result.success)
        assertEquals(0.0, result.feedKg, 1e-9)
        assertEquals(0.0, result.grindAreaCm2, 1e-9)
        assertEquals(0.0, result.yieldRate, 1e-9)
    }

    @Test
    fun `空批次汇总回全零摘要`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.averageFeedKg, 1e-9)
        assertEquals(0.0, summary.averageYieldRate, 1e-9)
    }

    @Test
    fun `汇总按成功失败分桶且均值只取有效批次`() {
        val valid = host.calculate(normalInput())
        val invalid = host.calculate(HerbmillformInput(0.0, 12.0, 10.0))
        val summary = stats.summarize(listOf(valid, invalid))
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(1, summary.invalidByCode[HerbmillformErrorCode.LENGTH_INVALID])
    }

    @Test
    fun `空批次合格率记零`() {
        assertEquals(0.0, stats.validRate(emptyList()), 1e-9)
    }

    @Test
    fun `边界下限形制可核算`() {
        val result = host.calculate(
            HerbmillformInput(
                lengthCm = HerbmillformLimits.MIN_LENGTH_CM,
                mouthWidthCm = HerbmillformLimits.MIN_WIDTH_CM,
                rollerDiameterCm = HerbmillformLimits.MIN_DIAMETER_CM
            )
        )
        assertTrue(result.success)
    }

    // 对账 · 行程碾次：槽长除以轮径向下取整；轮径非正回零。
    @Test
    fun `passes per stroke floor and zero for non positive roller`() {
        assertEquals(6, host.passesPerStroke(60.0, 10.0))
        assertEquals(0, host.passesPerStroke(60.0, -1.0))
    }

    // 对账 · 行程碾次：非有限槽长/轮径（NaN/±Inf）按无计返零，不饱和成 Int.MAX。
    @Test
    fun `passes per stroke returns zero for non finite input`() {
        assertEquals(0, host.passesPerStroke(Double.POSITIVE_INFINITY, 10.0))
        assertEquals(0, host.passesPerStroke(60.0, Double.NEGATIVE_INFINITY))
        assertEquals(0, host.passesPerStroke(Double.NaN, 10.0))
    }

    // 对账 · 投料档位：常规槽落中料档；批次轮次非正时批次产量回零。
    @Test
    fun `feed level medium and batch output zero for non positive cycles`() {
        val result = host.calculate(normalInput())
        assertEquals(FeedLevel.MEDIUM, host.assessFeedLevel(result.feedKg))
        assertEquals(0.0, host.estimateBatchOutput(normalInput(), 0), 1e-9)
    }
}
