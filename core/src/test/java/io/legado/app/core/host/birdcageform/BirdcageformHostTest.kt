package io.legado.app.core.host.birdcageform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/** 形制测算宿主测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。 */
class BirdcageformHostTest {

    private val host = BirdcageformHost()

    @Test
    fun `正常入参形制成立且数值为正`() {
        val r = host.evaluate(40.0, 100.0, 10.0)
        assertTrue(r.valid)
        assertEquals(FORMAT_OK, r.errorCode)
        assertTrue(r.barCount > 0)
        assertTrue(r.barLength > 0.0)
        assertTrue(r.cavityVolume > 0.0)
    }

    @Test
    fun `笼腔体积按直圆柱公式计算`() {
        val r = host.evaluate(40.0, 100.0, 10.0)
        val expect = PI * 20.0 * 20.0 * 100.0
        assertEquals(expect, r.cavityVolume, 1e-6)
    }

    @Test
    fun `条数按周长除条距向上取整`() {
        val r = host.evaluate(40.0, 100.0, 20.0)
        val expect = kotlin.math.ceil(PI * 40.0 / 20.0).toInt()
        assertEquals(expect, r.barCount)
    }

    @Test
    fun `圈周长等于圆周率乘口径`() {
        val r = host.evaluate(40.0, 100.0, 10.0)
        assertEquals(PI * 40.0, r.circumference, 1e-6)
    }

    @Test
    fun `条距为零返回除零错误码且不抛异常`() {
        val r = host.evaluate(40.0, 100.0, 0.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_SPACING_ZERO, r.errorCode)
        assertNotNull(r)
    }

    @Test
    fun `笼径为负返回直径错误码`() {
        val r = host.evaluate(-10.0, 100.0, 10.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_DIAMETER, r.errorCode)
    }

    @Test
    fun `笼高为负返回高度错误码`() {
        val r = host.evaluate(40.0, -10.0, 10.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_HEIGHT, r.errorCode)
    }

    @Test
    fun `条距为负返回条距负值错误码`() {
        val r = host.evaluate(40.0, 100.0, -5.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_SPACING_NEG, r.errorCode)
    }

    @Test
    fun `笼径为 NaN 返回 NaN 错误码`() {
        val r = host.evaluate(Double.NaN, 100.0, 10.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_NAN, r.errorCode)
    }

    @Test
    fun `条距为 NaN 返回 NaN 错误码`() {
        val r = host.evaluate(40.0, 100.0, Double.NaN)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_NAN, r.errorCode)
    }

    @Test
    fun `笼径低于下限返回区间错误码`() {
        val r = host.evaluate(10.0, 100.0, 10.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_DIAMETER_RANGE, r.errorCode)
    }

    @Test
    fun `笼径高于上限返回区间错误码`() {
        val r = host.evaluate(600.0, 100.0, 10.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_DIAMETER_RANGE, r.errorCode)
    }

    @Test
    fun `笼高低于下限返回区间错误码`() {
        val r = host.evaluate(40.0, 10.0, 10.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_HEIGHT_RANGE, r.errorCode)
    }

    @Test
    fun `条距低于下限返回区间错误码`() {
        val r = host.evaluate(40.0, 100.0, 0.5)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_SPACING_RANGE, r.errorCode)
    }

    @Test
    fun `条距高于上限返回区间错误码`() {
        val r = host.evaluate(40.0, 100.0, 80.0)
        assertFalse(r.valid)
        assertEquals(FORMAT_ERR_SPACING_RANGE, r.errorCode)
    }

    @Test
    fun `边界口径取下限仍判有效`() {
        val r = host.evaluate(DIAMETER_MIN, HEIGHT_MIN, SPACING_MIN)
        assertTrue(r.valid)
    }

    @Test
    fun `边界口径取上限仍判有效`() {
        val r = host.evaluate(DIAMETER_MAX, HEIGHT_MAX, SPACING_MAX)
        assertTrue(r.valid)
    }

    @Test
    fun `同一入参两次结果一致幂等`() {
        val a = host.evaluate(40.0, 100.0, 10.0)
        val b = host.evaluate(40.0, 100.0, 10.0)
        assertEquals(a, b)
    }

    @Test
    fun `非法结果数值字段回退为确定零值`() {
        val r = host.evaluate(0.0, 0.0, 0.0)
        assertEquals(0, r.barCount)
        assertEquals(0.0, r.barLength, 1e-9)
        assertEquals(0.0, r.cavityVolume, 1e-9)
    }

    @Test
    fun `空批次汇总全零且不抛异常`() {
        val s = BirdcageformStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.validCount)
        assertEquals(0.0, s.avgVolume, 1e-9)
        assertEquals(0.0, BirdcageformStats.validityRate(s), 1e-9)
    }

    @Test
    fun `汇总区分有效与非法并按错误码计数`() {
        val list = listOf(
            host.evaluate(40.0, 100.0, 10.0),
            host.evaluate(40.0, 100.0, 0.0),
            host.evaluate(-1.0, 100.0, 10.0)
        )
        val s = BirdcageformStats.summarize(list)
        assertEquals(3, s.total)
        assertEquals(1, s.validCount)
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.invalidByCode[FORMAT_ERR_SPACING_ZERO])
        assertEquals(1, s.invalidByCode[FORMAT_ERR_DIAMETER])
    }

    @Test
    fun `描述文案有效与非法各成一句`() {
        assertTrue(host.describe(host.evaluate(40.0, 100.0, 10.0)).contains("条数"))
        assertTrue(host.describe(host.evaluate(-1.0, 100.0, 10.0)).contains("不成立"))
    }

    @Test
    fun `派生细目按几何量取值非法回落零`() {
        val r = host.evaluate(40.0, 100.0, 10.0)
        val d = host.buildDetail(r)
        assertEquals(40.0 * PI * 100.0, d.surfaceArea, 1e-6)
        assertEquals(40.0 * PI / 13.0, d.actualSpacing, 1e-6)
        assertEquals(108.0, d.plannedBarLength, 1e-9)
        assertEquals(40000.0 * PI / 1000.0, d.volumeCubicCm3, 1e-6)
        val bad = host.buildDetail(host.evaluate(-1.0, 100.0, 10.0))
        assertEquals(0.0, bad.surfaceArea, 1e-9)
        assertEquals(0.0, bad.actualSpacing, 1e-9)
        assertEquals(0.0, bad.plannedBarLength, 1e-9)
        assertEquals(0.0, bad.volumeCubicCm3, 1e-9)
        assertTrue(host.describeDetail(d).contains("实际条距"))
    }

    @Test
    fun `区间取数与边界判定`() {
        val b = host.bounds()
        assertEquals(DIAMETER_MIN, b.diameterMin, 1e-9)
        assertEquals(SPACING_MAX, b.spacingMax, 1e-9)
        assertTrue(host.isWithinBounds(40.0, 100.0, 10.0))
        assertFalse(host.isWithinBounds(10.0, 100.0, 10.0))
        assertEquals(2, host.ringCount())
    }

    @Test
    fun `批量测算保留顺序与非法件`() {
        val list = host.batchEvaluate(
            listOf(BirdcageformInput(40.0, 100.0, 10.0), BirdcageformInput(-1.0, 100.0, 10.0))
        )
        assertEquals(2, list.size)
        assertTrue(list[0].valid)
        assertFalse(list[1].valid)
    }

    @Test
    fun `两件体积比较与比值`() {
        val a = host.evaluate(40.0, 100.0, 10.0)
        val b = host.evaluate(60.0, 120.0, 10.0)
        assertEquals(1, host.compareVolume(b, a))
        assertEquals(-1, host.compareVolume(a, b))
        assertEquals(0, host.compareVolume(a, a))
        assertEquals(2.7, host.volumeRatio(b, a), 1e-9)
        assertEquals(0.0, host.volumeRatio(b, host.evaluate(-1.0, 100.0, 10.0)), 1e-9)
    }

    @Test
    fun `双有效汇总极值与派生率`() {
        val list = listOf(
            host.evaluate(40.0, 100.0, 10.0),
            host.evaluate(60.0, 120.0, 10.0)
        )
        val s = BirdcageformStats.summarize(list)
        assertEquals(2, s.validCount)
        assertEquals(32, s.totalBars)
        assertEquals(19, s.maxBars)
        assertEquals(13, s.minBars)
        assertEquals(108000.0 * PI, s.maxVolume, 1e-6)
        assertEquals(40000.0 * PI, s.minVolume, 1e-6)
        // 契约补码线虚构成员：volumeSpread 是 BirdcageformStats 计算器方法（接 summary 参数），并非 Summary 属性；已按主源实际 API 改写，未新增主源成员。
        assertEquals(68000.0 * PI, BirdcageformStats.volumeSpread(s), 1e-6)
        assertEquals(1.0, BirdcageformStats.validityRate(s), 1e-9)
        assertEquals(1.0, BirdcageformStats.validRatio(s), 1e-9)
        assertEquals(148000.0 * PI / 32.0, BirdcageformStats.volumePerBar(s), 1e-6)
        assertEquals(32.0 / (148000.0 * PI / 1000.0), BirdcageformStats.barsPerCubicCm(s), 1e-6)
        assertEquals(220.0 / 32.0, BirdcageformStats.lengthPerBar(s), 1e-9)
        assertEquals(108000.0 * PI, BirdcageformStats.pickLargest(list)!!.cavityVolume, 1e-6)
        assertEquals(40000.0 * PI, BirdcageformStats.pickSmallest(list)!!.cavityVolume, 1e-6)
        assertEquals(2, BirdcageformStats.validOnly(list).size)
    }

    @Test
    fun `空汇总派生率回落零`() {
        val s = BirdcageformStats.summarize(emptyList())
        assertEquals(0.0, BirdcageformStats.volumePerBar(s), 1e-9)
        assertEquals(0.0, BirdcageformStats.barsPerCubicCm(s), 1e-9)
        assertEquals(0.0, BirdcageformStats.lengthPerBar(s), 1e-9)
        assertEquals(null, BirdcageformStats.pickLargest(emptyList()))
    }
}
