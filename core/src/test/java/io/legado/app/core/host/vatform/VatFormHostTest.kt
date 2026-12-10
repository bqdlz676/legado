package io.legado.app.core.host.vatform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓮身形制单测。
 * 覆盖：正常推算、边界值（下限/0/极大/NaN/Inf）、非法入参、幂等、空态汇总、错误码归属。
 */
class VatFormHostTest {

    private val host = VatFormHost()
    private val aggregator = VatFormStatsAggregator()

    @Test
    fun `合法瓮型应返回成功码`() {
        val r = host.form(300.0, 120.0, 400.0)
        assertEquals(VatFormModel.CODE_OK, r.errorCode)
        assertTrue(r.isValid)
    }

    @Test
    fun `合法瓮型容水量应为正`() {
        val r = host.form(300.0, 120.0, 400.0)
        assertTrue(r.capacityMl > 0.0)
    }

    @Test
    fun `合法瓮型湿重应为正`() {
        val r = host.form(300.0, 120.0, 400.0)
        assertTrue(r.wetWeightG > 0.0)
    }

    @Test
    fun `敛口瓮坡度应为非负`() {
        val r = host.form(300.0, 120.0, 400.0)
        assertTrue(r.wallSlopeDeg >= 0.0)
    }

    @Test
    fun `腹径低于下限判腹径越界`() {
        val r = host.form(10.0, 20.0, 60.0)
        assertEquals(VatFormModel.CODE_BELLY_OUT, r.errorCode)
    }

    @Test
    fun `腹径超过上限判腹径越界`() {
        val r = host.form(9999.0, 200.0, 400.0)
        assertEquals(VatFormModel.CODE_BELLY_OUT, r.errorCode)
    }

    @Test
    fun `口沿径低于下限判口沿越界`() {
        val r = host.form(300.0, 5.0, 400.0)
        assertEquals(VatFormModel.CODE_MOUTH_OUT, r.errorCode)
    }

    @Test
    fun `口沿径超过上限判口沿越界`() {
        val r = host.form(300.0, 500.0, 400.0)
        assertEquals(VatFormModel.CODE_MOUTH_OUT, r.errorCode)
    }

    @Test
    fun `器高低于下限判器高越界`() {
        val r = host.form(300.0, 120.0, 10.0)
        assertEquals(VatFormModel.CODE_HEIGHT_OUT, r.errorCode)
    }

    @Test
    fun `器高超过上限判器高越界`() {
        val r = host.form(300.0, 120.0, 9999.0)
        assertEquals(VatFormModel.CODE_HEIGHT_OUT, r.errorCode)
    }

    @Test
    fun `腹径为 NaN 判非有限数`() {
        val r = host.form(Double.NaN, 120.0, 400.0)
        assertEquals(VatFormModel.CODE_NON_FINITE, r.errorCode)
    }

    @Test
    fun `器高为无穷大判非有限数`() {
        val r = host.form(300.0, 120.0, Double.POSITIVE_INFINITY)
        assertEquals(VatFormModel.CODE_NON_FINITE, r.errorCode)
    }

    @Test
    fun `器高为零判器高越界且不抛异常`() {
        val r = host.form(300.0, 120.0, 0.0)
        assertEquals(VatFormModel.CODE_HEIGHT_OUT, r.errorCode)
    }

    @Test
    fun `口沿径大于腹径判形制不自洽`() {
        val r = host.form(120.0, 300.0, 400.0)
        assertEquals(VatFormModel.CODE_MOUTH_OVER_BELLY, r.errorCode)
    }

    @Test
    fun `三项取区间下限应判合法`() {
        val r = host.form(60.0, 20.0, 60.0)
        assertEquals(VatFormModel.CODE_OK, r.errorCode)
    }

    @Test
    fun `同一入参重复推算结果一致（幂等）`() {
        val first = host.form(240.0, 100.0, 320.0)
        val second = host.form(240.0, 100.0, 320.0)
        assertEquals(first, second)
    }

    @Test
    fun `空批汇总返回空态对象而非 null`() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(VatFormStats.EMPTY, stats)
    }

    @Test
    fun `汇总只统计合法件的容量均值`() {
        val items = listOf(
            host.form(300.0, 120.0, 400.0),
            host.form(200.0, 90.0, 300.0),
            host.form(10.0, 20.0, 60.0)
        )
        val stats = aggregator.summarize(items)
        assertEquals(3, stats.total)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.errorCount)
        assertTrue(stats.avgCapacityMl > 0.0)
    }

    @Test
    fun `错误码计数与实际失败件一致`() {
        val items = listOf(
            host.form(10.0, 20.0, 60.0),
            host.form(300.0, 5.0, 400.0),
            host.form(300.0, 120.0, 400.0)
        )
        assertEquals(1, aggregator.countByError(items, VatFormModel.CODE_BELLY_OUT))
        assertEquals(1, aggregator.countByError(items, VatFormModel.CODE_MOUTH_OUT))
    }
}
