package io.legado.app.core.host.millstoneform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨盘形制 Host 单测：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态与聚合。
 */
class MillstoneFormHostTest {

    private val host = MillstoneFormHost()

    private fun normalInput() = FormInput(diameterCm = 60.0, toothDepthMm = 2.0, rpm = 24.0)

    @Test
    fun `正常入参返回成功且带估算结果`() {
        val result = host.evaluate(normalInput())
        assertEquals(FormError.OK, result.code)
        assertNotNull(result.measure)
    }

    @Test
    fun `单转研磨面积为正且随盘径增大`() {
        val small = host.evaluate(FormInput(30.0, 2.0, 24.0)).measure!!
        val large = host.evaluate(FormInput(60.0, 2.0, 24.0)).measure!!
        assertTrue(small.turnAreaCm2 > 0.0)
        assertTrue(large.turnAreaCm2 > small.turnAreaCm2)
    }

    @Test
    fun `齿沟容积为正`() {
        val measure = host.evaluate(normalInput()).measure!!
        assertTrue(measure.grooveVolumeCm3 > 0.0)
    }

    @Test
    fun `每小时磨粉量为正且随转速增大`() {
        val slow = host.evaluate(FormInput(60.0, 2.0, 12.0)).measure!!
        val fast = host.evaluate(FormInput(60.0, 2.0, 24.0)).measure!!
        assertTrue(slow.powderKgPerHour > 0.0)
        assertTrue(fast.powderKgPerHour > slow.powderKgPerHour)
    }

    @Test
    fun `直径为零判越界不抛异常`() {
        val result = host.evaluate(FormInput(0.0, 2.0, 24.0))
        assertEquals(FormError.ERR_DIAMETER, result.code)
        assertNull(result.measure)
    }

    @Test
    fun `直径为负判越界`() {
        val result = host.evaluate(FormInput(-10.0, 2.0, 24.0))
        assertEquals(FormError.ERR_DIAMETER, result.code)
    }

    @Test
    fun `齿深为零判越界`() {
        val result = host.evaluate(FormInput(60.0, 0.0, 24.0))
        assertEquals(FormError.ERR_DEPTH, result.code)
    }

    @Test
    fun `齿深为负判越界`() {
        val result = host.evaluate(FormInput(60.0, -1.0, 24.0))
        assertEquals(FormError.ERR_DEPTH, result.code)
    }

    @Test
    fun `转速为零判越界`() {
        val result = host.evaluate(FormInput(60.0, 2.0, 0.0))
        assertEquals(FormError.ERR_RPM, result.code)
    }

    @Test
    fun `转速为负判越界`() {
        val result = host.evaluate(FormInput(60.0, 2.0, -5.0))
        assertEquals(FormError.ERR_RPM, result.code)
    }

    @Test
    fun `直径 NaN 判非有限值不抛异常`() {
        val result = host.evaluate(FormInput(Double.NaN, 2.0, 24.0))
        assertEquals(FormError.ERR_NON_FINITE, result.code)
        assertNull(result.measure)
    }

    @Test
    fun `齿深 NaN 判非有限值`() {
        val result = host.evaluate(FormInput(60.0, Double.NaN, 24.0))
        assertEquals(FormError.ERR_NON_FINITE, result.code)
    }

    @Test
    fun `转速 NaN 判非有限值`() {
        val result = host.evaluate(FormInput(60.0, 2.0, Double.NaN))
        assertEquals(FormError.ERR_NON_FINITE, result.code)
    }

    @Test
    fun `直径超出上限判极巨越界`() {
        val result = host.evaluate(FormInput(9999.0, 2.0, 24.0))
        assertEquals(FormError.ERR_DIAMETER, result.code)
    }

    @Test
    fun `直径低于下限判极微越界`() {
        val result = host.evaluate(FormInput(1.0, 2.0, 24.0))
        assertEquals(FormError.ERR_DIAMETER, result.code)
    }

    @Test
    fun `转速超出上限判越界`() {
        val result = host.evaluate(FormInput(60.0, 2.0, 999.0))
        assertEquals(FormError.ERR_RPM, result.code)
    }

    @Test
    fun `同一份入参两次评估结果一致（幂等）`() {
        val first = host.evaluate(normalInput())
        val second = host.evaluate(normalInput())
        assertEquals(first, second)
    }

    @Test
    fun `直径取下限边界值接受`() {
        val (min, _) = host.diameterBounds()
        val result = host.evaluate(FormInput(min, 2.0, 24.0))
        assertEquals(FormError.OK, result.code)
    }

    @Test
    fun `直径取上限边界值接受`() {
        val (_, max) = host.diameterBounds()
        val result = host.evaluate(FormInput(max, 2.0, 24.0))
        assertEquals(FormError.OK, result.code)
    }

    @Test
    fun `聚合器空态均值极值归零`() {
        val stats = FormStatsAggregator().summarize()
        assertEquals(0, stats.total)
        assertEquals(0, stats.success)
        assertEquals(0.0, stats.avgPowderKgPerHour, 1e-9)
    }

    @Test
    fun `聚合器区分成功与失败计数`() {
        val aggregator = FormStatsAggregator()
        aggregator.add(host.evaluate(normalInput()))
        aggregator.add(host.evaluate(FormInput(0.0, 2.0, 24.0)))
        val stats = aggregator.summarize()
        assertEquals(2, stats.total)
        assertEquals(1, stats.success)
        assertEquals(1, stats.errorCount)
    }

    @Test
    fun `堆密度常量为正保证除零防护`() {
        assertTrue(FormConstants.FLOUR_DENSITY_G_PER_CM3 > 0.0)
    }

    @Test
    fun `齿深上下限边界值接受`() {
        val (min, max) = host.depthBounds()
        assertEquals(FormError.OK, host.evaluate(FormInput(60.0, min, 24.0)).code)
        assertEquals(FormError.OK, host.evaluate(FormInput(60.0, max, 24.0)).code)
    }

    @Test
    fun `转速上下限边界值接受`() {
        val (min, max) = host.rpmBounds()
        assertEquals(FormError.OK, host.evaluate(FormInput(60.0, 2.0, min)).code)
        assertEquals(FormError.OK, host.evaluate(FormInput(60.0, 2.0, max)).code)
    }

    @Test
    fun `bandOf maps diameter to size band`() {
        assertEquals(FormSizeBand.SMALL, host.bandOf(30.0))
        assertEquals(FormSizeBand.MEDIUM, host.bandOf(60.0))
        assertEquals(FormSizeBand.LARGE, host.bandOf(80.0))
    }

    @Test
    fun `aggregator success rate and band counts`() {
        val aggregator = FormStatsAggregator()
        aggregator.add(host.evaluate(FormInput(30.0, 2.0, 24.0)))
        aggregator.add(host.evaluate(FormInput(60.0, 2.0, 24.0)))
        val stats = aggregator.summarize()
        assertEquals(1.0, stats.successRate, 1e-9)
        assertEquals(1, stats.bandCounts["小盘"])
        assertEquals(1, stats.bandCounts["中盘"])
    }

    @Test
    fun `validate lists issues for invalid input`() {
        assertTrue(host.validate(FormInput(0.0, 0.0, 0.0)).isNotEmpty())
        assertTrue(host.validate(normalInput()).isEmpty())
    }

    @Test
    fun `evaluateBatch preserves order and length`() {
        val inputs = listOf(normalInput(), FormInput(0.0, 2.0, 24.0))
        val results = host.evaluateBatch(inputs)
        assertEquals(2, results.size)
        assertEquals(FormError.OK, results[0].code)
        assertEquals(FormError.ERR_DIAMETER, results[1].code)
    }
}
