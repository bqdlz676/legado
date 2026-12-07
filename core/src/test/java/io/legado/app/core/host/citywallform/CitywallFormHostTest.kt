package io.legado.app.core.host.citywallform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 城垣围合度宿主测试。
 * 覆盖正常折线、边界（0 点/1 点/极大坐标/NaN）、非法入参、幂等、空态与分档归属。
 */
class CitywallFormHostTest {

    private fun pt(x: Double, y: Double) = CitywallFormPoint(x, y)

    @Test
    fun `直角折线总长两段且计一处转折`() {
        val points = listOf(pt(0.0, 0.0), pt(10.0, 0.0), pt(10.0, 10.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(CitywallFormHost.ERR_OK, r.errorCode)
        assertEquals(20.0, r.totalLength, 1.0e-9)
        assertEquals(1, r.turnCount)
        assertEquals(2, r.segmentCount)
    }

    @Test
    fun `两点直线无转折围合度为零`() {
        val points = listOf(pt(0.0, 0.0), pt(10.0, 0.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(CitywallFormHost.ERR_OK, r.errorCode)
        assertEquals(0, r.turnCount)
        assertEquals(0.0, r.closureRatio, 1.0e-9)
    }

    @Test
    fun `空折线返回点数不足错误码`() {
        val r = CitywallFormHost.analyze(emptyList())
        assertEquals(CitywallFormHost.ERR_TOO_FEW_POINTS, r.errorCode)
        assertEquals(0.0, r.totalLength, 1.0e-9)
    }

    @Test
    fun `单点返回点数不足错误码`() {
        val r = CitywallFormHost.analyze(listOf(pt(3.0, 4.0)))
        assertEquals(CitywallFormHost.ERR_TOO_FEW_POINTS, r.errorCode)
    }

    @Test
    fun `坐标含 NaN 返回坐标非法错误码`() {
        val points = listOf(pt(0.0, 0.0), pt(Double.NaN, 5.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(CitywallFormHost.ERR_COORD_INVALID, r.errorCode)
    }

    @Test
    fun `坐标越界返回坐标非法错误码`() {
        val points = listOf(pt(0.0, 0.0), pt(2.0e6, 5.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(CitywallFormHost.ERR_COORD_INVALID, r.errorCode)
    }

    @Test
    fun `全长退化零长返回退化错误码`() {
        val points = listOf(pt(7.0, 7.0), pt(7.0, 7.0), pt(7.0, 7.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(CitywallFormHost.ERR_DEGENERATE, r.errorCode)
    }

    @Test
    fun `顺势直线不计转折`() {
        val points = listOf(pt(0.0, 0.0), pt(5.0, 0.0), pt(10.0, 0.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(0, r.turnCount)
    }

    @Test
    fun `首尾相接闭合折线围合度接近一`() {
        val points = listOf(
            pt(0.0, 0.0), pt(10.0, 0.0), pt(10.0, 10.0), pt(0.0, 10.0), pt(0.0, 0.0)
        )
        val r = CitywallFormHost.analyze(points)
        assertTrue(r.closureRatio > 0.99)
    }

    @Test
    fun `同输入两次分析结果一致幂等`() {
        val points = listOf(pt(0.0, 0.0), pt(4.0, 0.0), pt(4.0, 3.0))
        val first = CitywallFormHost.analyze(points)
        val second = CitywallFormHost.analyze(points)
        assertEquals(first, second)
    }

    @Test
    fun `合法边界坐标不报错`() {
        val points = listOf(pt(CITYWALL_FORM_COORD_MAX, 0.0), pt(CITYWALL_FORM_COORD_MIN, 1.0))
        val r = CitywallFormHost.analyze(points)
        assertEquals(CitywallFormHost.ERR_OK, r.errorCode)
    }

    @Test
    fun `墙段列表入口与点列入口结果一致`() {
        val segments = listOf(
            CitywallFormSegment(pt(0.0, 0.0), pt(10.0, 0.0)),
            CitywallFormSegment(pt(10.0, 0.0), pt(10.0, 10.0))
        )
        val bySegments = CitywallFormHost.analyzeSegments(segments)
        val byPoints = CitywallFormHost.analyze(listOf(pt(0.0, 0.0), pt(10.0, 0.0), pt(10.0, 10.0)))
        assertEquals(byPoints, bySegments)
    }

    @Test
    fun `围合度始终截断在零一之间`() {
        val points = listOf(pt(0.0, 0.0), pt(1.0, 1.0))
        val r = CitywallFormHost.analyze(points)
        assertTrue(r.closureRatio >= 0.0 && r.closureRatio <= 1.0)
    }

    @Test
    fun `错误码注记均为非空中文`() {
        for (code in listOf(
            CitywallFormHost.ERR_OK,
            CitywallFormHost.ERR_TOO_FEW_POINTS,
            CitywallFormHost.ERR_COORD_INVALID,
            CitywallFormHost.ERR_DEGENERATE
        )) {
            assertTrue(CitywallFormHost.describeErrorCode(code).isNotEmpty())
        }
    }

    @Test
    fun `空墙段列表返回点数不足`() {
        val r = CitywallFormHost.analyzeSegments(emptyList())
        assertEquals(CitywallFormHost.ERR_TOO_FEW_POINTS, r.errorCode)
    }

    @Test
    fun `批次汇总区分合法与异常样本`() {
        val results = listOf(
            CitywallFormHost.analyze(listOf(pt(0.0, 0.0), pt(10.0, 0.0), pt(10.0, 10.0))),
            CitywallFormHost.analyze(emptyList()),
            CitywallFormHost.analyze(listOf(pt(0.0, 0.0), pt(Double.NaN, 1.0)))
        )
        val snap = CitywallFormStats.summarize(results)
        assertEquals(3, snap.sampleSize)
        assertEquals(1, snap.validCount)
        assertEquals(2, snap.invalidCount)
        assertTrue(snap.invalidCount.toDouble() / snap.sampleSize > 0.5)
    }

    @Test
    fun `围合度分档边界归高档`() {
        assertEquals(CitywallFormStats.BAND_HALF, CitywallFormStats.bandOf(0.33))
        assertEquals(CitywallFormStats.BAND_CLOSED, CitywallFormStats.bandOf(0.66))
        assertEquals(CitywallFormStats.BAND_OPEN, CitywallFormStats.bandOf(0.10))
    }
}
