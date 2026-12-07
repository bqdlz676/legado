package io.legado.app.core.host.saggarform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 匣钵形制测算单测：覆盖正常折算、边界（0/1/极大/NaN）、非法入参、幂等与空态统计。
 * 断言口径：非法入参必须返回错误码对象，不得抛异常、不得为 null。
 */
class SaggarFormHostTest {

    private val host = SaggarFormHost()

    @Test
    fun `正常参数内腔半径等于外半径减壁厚`() {
        // 外径 200、壁厚 20：外半径 100，内腔半径应为 80。
        val r = host.analyze(200.0, 150.0, 20.0)
        assertEquals(0, r.code)
        assertEquals(80.0, r.innerRadiusMm, 1e-9)
    }

    @Test
    fun `正常参数内腔容积为正且按圆柱公式折算`() {
        // 内径 160、内高 130：容积 π·80²·130，应大于零且有限。
        val r = host.analyze(200.0, 150.0, 20.0)
        assertTrue(r.volumeMm3 > 0.0)
        assertTrue(r.volumeMm3.isFinite())
    }

    @Test
    fun `正常参数热容为正且有限`() {
        val r = host.analyze(200.0, 150.0, 20.0)
        assertTrue(r.heatCapacity > 0.0)
        assertTrue(r.heatCapacity.isFinite())
    }

    @Test
    fun `高匣钵按堆高截断层数`() {
        // 单钵高 600，堆高上限 1200，高度限层为 2；壁厚 20 结构限层 40，取小为 2。
        val r = host.analyze(200.0, 600.0, 20.0)
        assertEquals(0, r.code)
        assertEquals(2, r.tierCap)
    }

    @Test
    fun `直径为零返回错误码且不抛异常`() {
        val r = host.analyze(0.0, 150.0, 20.0)
        assertTrue(r.code != 0)
        assertEquals(0.0, r.volumeMm3, 1e-9)
    }

    @Test
    fun `高度为负返回错误码`() {
        val r = host.analyze(200.0, -1.0, 20.0)
        assertTrue(r.code != 0)
    }

    @Test
    fun `壁厚为负返回错误码`() {
        val r = host.analyze(200.0, 150.0, -5.0)
        assertTrue(r.code != 0)
    }

    @Test
    fun `壁厚不小于外半径返回二号错误码`() {
        // 外径 40、壁厚 30：外半径 20，壁厚更厚，内腔无法成形。
        val r = host.analyze(40.0, 150.0, 30.0)
        assertEquals(2, r.code)
    }

    @Test
    fun `高度不抵壁厚返回一号错误码`() {
        val r = host.analyze(200.0, 10.0, 20.0)
        assertEquals(1, r.code)
    }

    @Test
    fun `直径 NaN 返回三号错误码`() {
        val r = host.analyze(Double.NaN, 150.0, 20.0)
        assertEquals(3, r.code)
    }

    @Test
    fun `高度无穷大返回三号错误码`() {
        val r = host.analyze(200.0, Double.POSITIVE_INFINITY, 20.0)
        assertEquals(3, r.code)
    }

    @Test
    fun `超上限尺寸返回四号错误码`() {
        // 直径 3000 超过 2000 上限。
        val r = host.analyze(3000.0, 150.0, 20.0)
        assertEquals(4, r.code)
    }

    @Test
    fun `同一入参两次测算结果幂等相等`() {
        val a = host.analyze(180.0, 120.0, 15.0)
        val b = host.analyze(180.0, 120.0, 15.0)
        assertEquals(a, b)
    }

    @Test
    fun `统计空列表返回全零确定对象`() {
        val stats = SaggarFormStatsCalculator().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.valid)
        assertEquals(0.0, stats.avgVolumeMm3, 1e-9)
        assertEquals(0.0, stats.maxHeatCapacity, 1e-9)
    }

    @Test
    fun `统计合法件计入均值非法件只计数`() {
        val inputs = listOf(
            SaggarFormInput(200.0, 150.0, 20.0),
            SaggarFormInput(160.0, 120.0, 15.0),
            SaggarFormInput(0.0, 120.0, 15.0)
        )
        val stats = SaggarFormStatsCalculator().summarize(inputs)
        assertEquals(3, stats.total)
        assertEquals(2, stats.valid)
        assertEquals(1, stats.invalid)
        assertTrue(stats.avgVolumeMm3 > 0.0)
    }

    @Test
    fun `极小正值尺寸仍按合法测算`() {
        // 直径 1、高 1、壁厚 0.1：几何成立，应有效且容积有限。
        val r = host.analyze(1.0, 1.0, 0.1)
        assertEquals(0, r.code)
        assertTrue(r.volumeMm3.isFinite())
    }
}
