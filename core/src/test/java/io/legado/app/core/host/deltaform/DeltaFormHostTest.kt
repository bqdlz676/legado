package io.legado.app.core.host.deltaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 轮廓包测试：覆盖正常三角/方形、空态、单点、越界、脏值、退化、幂等与统计汇总。
class DeltaFormHostTest {

    private val host = DeltaFormHost()

    @Test
    fun `空序列返回 E_EMPTY 不抛异常`() {
        val res = host.analyze(DeltaFormSample(emptyList()))
        assertTrue(res is DeltaFormResult.Failure)
        assertEquals(DeltaFormError.E_EMPTY, (res as DeltaFormResult.Failure).code)
    }

    @Test
    fun `单点返回 E_TOO_FEW`() {
        val res = host.analyze(DeltaFormSample(listOf(DeltaGeoPoint(10.0, 20.0))))
        assertEquals(DeltaFormError.E_TOO_FEW, (res as DeltaFormResult.Failure).code)
    }

    @Test
    fun `两点返回 E_TOO_FEW`() {
        val res = host.analyze(
            DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(1.0, 1.0)))
        )
        assertEquals(DeltaFormError.E_TOO_FEW, (res as DeltaFormResult.Failure).code)
    }

    @Test
    fun `纬度 NaN 返回 E_COORD_NAN`() {
        val pts = listOf(DeltaGeoPoint(Double.NaN, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))
        assertEquals(DeltaFormError.E_COORD_NAN, (host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Failure).code)
    }

    @Test
    fun `经度无穷返回 E_COORD_INF`() {
        val pts = listOf(
            DeltaGeoPoint(0.0, Double.POSITIVE_INFINITY),
            DeltaGeoPoint(0.0, 1.0),
            DeltaGeoPoint(1.0, 0.0)
        )
        assertEquals(DeltaFormError.E_COORD_INF, (host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Failure).code)
    }

    @Test
    fun `纬度越界返回 E_RANGE`() {
        val pts = listOf(DeltaGeoPoint(91.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))
        assertEquals(DeltaFormError.E_RANGE, (host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Failure).code)
    }

    @Test
    fun `经度越界返回 E_RANGE`() {
        val pts = listOf(DeltaGeoPoint(0.0, -181.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))
        assertEquals(DeltaFormError.E_RANGE, (host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Failure).code)
    }

    @Test
    fun `直角三角形面积为半平方度`() {
        val pts = listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))
        val res = host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Success
        assertEquals(0.5, res.value.areaDeg2, 1e-9)
        assertTrue(res.value.perimeterDeg > 0.0)
    }

    @Test
    fun `方形周长为四且紧凑度落在零一之间`() {
        val pts = listOf(
            DeltaGeoPoint(0.0, 0.0),
            DeltaGeoPoint(0.0, 1.0),
            DeltaGeoPoint(1.0, 1.0),
            DeltaGeoPoint(1.0, 0.0)
        )
        val res = host.analyze(DeltaFormSample(pts, closed = true)) as DeltaFormResult.Success
        assertEquals(1.0, res.value.areaDeg2, 1e-9)
        assertEquals(4.0, res.value.perimeterDeg, 1e-9)
        assertTrue(res.value.compactness in 0.0..1.0)
    }

    @Test
    fun `共线三点返回 E_DEGENERATE`() {
        val pts = listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(1.0, 1.0), DeltaGeoPoint(2.0, 2.0))
        assertEquals(DeltaFormError.E_DEGENERATE, (host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Failure).code)
    }

    @Test
    fun `重复点构成退化轮廓`() {
        val pts = listOf(DeltaGeoPoint(5.0, 5.0), DeltaGeoPoint(5.0, 5.0), DeltaGeoPoint(5.0, 5.0))
        assertEquals(DeltaFormError.E_DEGENERATE, (host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Failure).code)
    }

    @Test
    fun `同一序列两次计算结果一致即幂等`() {
        val pts = listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))
        val first = host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Success
        val second = host.analyze(DeltaFormSample(pts)) as DeltaFormResult.Success
        assertEquals(first.value.areaDeg2, second.value.areaDeg2, 1e-12)
        assertEquals(first.value.compactness, second.value.compactness, 1e-12)
    }

    @Test
    fun `未闭合与手工闭合结果口径一致`() {
        val open = listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))
        val closed = open + open.first()
        val a = host.analyze(DeltaFormSample(open)) as DeltaFormResult.Success
        val b = host.analyze(DeltaFormSample(closed, closed = true)) as DeltaFormResult.Success
        assertEquals(a.value.areaDeg2, b.value.areaDeg2, 1e-12)
    }

    @Test
    fun `紧凑度分级等值归入更高档`() {
        assertEquals(DeltaCompactBand.MILD, DeltaCompactBand.of(0.50))
        assertEquals(DeltaCompactBand.ROUND, DeltaCompactBand.of(0.75))
    }

    @Test
    fun `统计汇总成功失败计数与错误分组`() {
        val statsHost = DeltaFormStatsHost()
        val results = listOf(
            host.analyze(DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0)))),
            host.analyze(DeltaFormSample(emptyList()))
        )
        val stats = statsHost.summarize(results)
        assertEquals(2, stats.total)
        assertEquals(1, stats.successCount)
        assertEquals(1, stats.failureCount)
        assertEquals(1, statsHost.groupByError(results)[DeltaFormError.E_EMPTY])
    }

    @Test
    fun `最大面积轮廓被挑出`() {
        val statsHost = DeltaFormStatsHost()
        val small = host.analyze(DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 0.1), DeltaGeoPoint(0.1, 0.0))))
        val big = host.analyze(DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))))
        val largest = statsHost.largestArea(listOf(small, big))
        assertTrue(largest != null)
        assertEquals(0.5, largest!!.areaDeg2, 1e-9)
    }

    @Test
    fun `外包矩形取四界空序列回 null`() {
        val box = host.boundingBox(DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))))
        assertTrue(box != null)
        assertEquals(0.0, box!!.latMin, 1e-9)
        assertEquals(1.0, box.latMax, 1e-9)
        assertEquals(0.0, box.lonMin, 1e-9)
        assertEquals(1.0, box.lonMax, 1e-9)
        assertEquals(null, host.boundingBox(DeltaFormSample(emptyList())))
    }

    @Test
    fun `方形圆整直角三角不圆整`() {
        val square = host.analyze(
            DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 1.0), DeltaGeoPoint(1.0, 0.0)), closed = true)
        ) as DeltaFormResult.Success
        val triangle = host.analyze(
            DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0)))
        ) as DeltaFormResult.Success
        assertTrue(host.isRound(square.value))
        assertFalse(host.isRound(triangle.value))
    }

    @Test
    fun `描述文案拼面积周长与档位`() {
        val square = host.analyze(
            DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 1.0), DeltaGeoPoint(1.0, 0.0)), closed = true)
        ) as DeltaFormResult.Success
        val text = host.describe(square.value)
        assertTrue(text.contains("1.000"))
        assertTrue(text.contains("4.000"))
        assertTrue(text.contains("圆整"))
    }

    @Test
    fun `统计成功率失败率最小紧凑度与面积合计`() {
        val statsHost = DeltaFormStatsHost()
        val triangle = host.analyze(DeltaFormSample(listOf(DeltaGeoPoint(0.0, 0.0), DeltaGeoPoint(0.0, 1.0), DeltaGeoPoint(1.0, 0.0))))
        val empty = host.analyze(DeltaFormSample(emptyList()))
        val results = listOf(triangle, empty)
        val stats = statsHost.summarize(results)
        assertEquals(0.5, statsHost.successRate(stats), 1e-9)
        assertEquals(0.5, statsHost.failureRatio(results), 1e-9)
        // 直角三角周长 1+1+√2≈3.4142，紧凑度 4π·0.5/P²=0.5390120844526473（Host:96-97）
        assertEquals(0.5390120844526473, statsHost.minCompactness(results), 1e-9)
        assertEquals(0.5, statsHost.totalArea(results), 1e-9)
        assertTrue(statsHost.hasBand(stats, DeltaCompactBand.MILD))
        assertTrue(statsHost.activeBandLabels(stats).contains("中等"))
        assertEquals(0.5390120844526473, stats.avgCompactness, 1e-9)
        assertEquals(0.5, stats.maxAreaDeg2, 1e-9)
    }
}
