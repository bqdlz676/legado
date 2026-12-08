package io.legado.app.core.host.courtwallform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 围合形制单测：覆盖正常计算、边界（0/1/极大/NaN）、非法入参、幂等、空态与落档归属。
 * 口径对照 Model 层常量；断言用 delta 容忍浮点误差。
 */
class CourtwallFormHostTest {

    private val host = CourtwallFormHost()
    private val stats = CourtwallFormStats()

    @Test
    fun `正常方形围屋外面积等于边长平方`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 4))
        assertTrue(out.ok)
        assertEquals(400.0, out.outerArea, 1e-9)
    }

    @Test
    fun `净面积按四周各退一道墙厚计算`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 4))
        // 净边长 = 20 − 2×1 = 18，净面积 = 324
        assertEquals(324.0, out.netArea, 1e-9)
    }

    @Test
    fun `墙身体积按周长乘墙厚乘标准墙高`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 4))
        // 4 × 20 × 1 × 6 = 480
        assertEquals(480.0, out.wallVolume, 1e-9)
    }

    @Test
    fun `四座角楼覆盖周向三百六十度`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 4))
        assertEquals(360.0, out.towerCoverageAngle, 1e-9)
    }

    @Test
    fun `两座角楼覆盖一百八十度`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 2))
        assertEquals(180.0, out.towerCoverageAngle, 1e-9)
    }

    @Test
    fun `角楼超过四座覆盖角封顶三百六十度`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 8))
        assertEquals(360.0, out.towerCoverageAngle, 1e-9)
    }

    @Test
    fun `墙长 NaN 返回有限性错误码不抛异常`() {
        val out = host.evaluateSquare(FormInput(length = Double.NaN, thickness = 1.0, towers = 4))
        assertTrue(!out.ok)
        assertEquals(FormCode.LENGTH_NON_FINITE, out.code)
    }

    @Test
    fun `墙长为零返回非正错误码`() {
        val out = host.evaluateSquare(FormInput(length = 0.0, thickness = 1.0, towers = 4))
        assertTrue(!out.ok)
        assertEquals(FormCode.LENGTH_NON_POSITIVE, out.code)
    }

    @Test
    fun `墙长为负返回非正错误码`() {
        val out = host.evaluateSquare(FormInput(length = -5.0, thickness = 1.0, towers = 4))
        assertTrue(!out.ok)
        assertEquals(FormCode.LENGTH_NON_POSITIVE, out.code)
    }

    @Test
    fun `墙厚 NaN 返回墙厚有限性错误码`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = Double.NaN, towers = 4))
        assertTrue(!out.ok)
        assertEquals(FormCode.THICKNESS_NON_FINITE, out.code)
    }

    @Test
    fun `墙厚为负返回墙厚负错误码`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = -1.0, towers = 4))
        assertTrue(!out.ok)
        assertEquals(FormCode.THICKNESS_NEGATIVE, out.code)
    }

    @Test
    fun `墙厚吃掉内部空间返回几何错误码`() {
        val out = host.evaluateSquare(FormInput(length = 2.0, thickness = 2.0, towers = 4))
        assertTrue(!out.ok)
        assertEquals(FormCode.THICKNESS_EATS_INTERIOR, out.code)
    }

    @Test
    fun `角楼数为负返回楼数负错误码`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = -1))
        assertTrue(!out.ok)
        assertEquals(FormCode.TOWERS_NEGATIVE, out.code)
    }

    @Test
    fun `角楼数超上限返回超配错误码`() {
        val out = host.evaluateSquare(FormInput(length = 20.0, thickness = 1.0, towers = 9))
        assertTrue(!out.ok)
        assertEquals(FormCode.TOWERS_OVER_CAP, out.code)
    }

    @Test
    fun `同输入两次计算结果一致幂等`() {
        val first = host.evaluateSquare(FormInput(20.0, 1.0, 4))
        val second = host.evaluateSquare(FormInput(20.0, 1.0, 4))
        assertEquals(first.outerArea, second.outerArea, 1e-9)
        assertEquals(first.netArea, second.netArea, 1e-9)
        assertEquals(first.towerCoverageAngle, second.towerCoverageAngle, 1e-9)
    }

    @Test
    fun `错误结果派生统计利用率回零不除零`() {
        val out = host.evaluateSquare(FormInput(0.0, 1.0, 4))
        val derived = stats.deriveSquare(out, FormInput(0.0, 1.0, 4))
        assertEquals(0.0, derived.areaUtilization, 1e-9)
        assertEquals(SizeBand.NONE, derived.sizeBand)
    }

    @Test
    fun `矩形围屋外面积与周长正确`() {
        val out = host.evaluateRect(RectFormInput(30.0, 20.0, 1.0, 4))
        assertTrue(out.ok)
        assertEquals(600.0, out.outerArea, 1e-9)
        assertEquals(100.0, out.perimeter, 1e-9)
    }

    @Test
    fun `极大合法墙长不报错并落大型档`() {
        val out = host.evaluateSquare(FormInput(40.0, thickness = 1.0, towers = 4))
        assertTrue(out.ok)
        val derived = stats.deriveSquare(out, FormInput(40.0, 1.0, 4))
        // 外廓面积 40²=1600 ≥1500 落巨型档（Stats:109-114）
        assertEquals(SizeBand.HUGE, derived.sizeBand)
    }

    @Test
    fun `rect net area wall volume coverage aspect`() {
        val out = host.evaluateRect(RectFormInput(30.0, 20.0, 1.0, 4))
        assertEquals(504.0, out.netArea, 1e-9)
        assertEquals(600.0, out.wallVolume, 1e-9)
        assertEquals(360.0, out.towerCoverageAngle, 1e-9)
        val derived = stats.deriveRect(out, RectFormInput(30.0, 20.0, 1.0, 4))
        assertEquals(1.5, derived.aspectRatio, 1e-9)
        assertEquals(SizeBand.LARGE, derived.sizeBand)
    }

    @Test
    fun `rect width finite sign and interior and tower guards`() {
        assertEquals(FormCode.WIDTH_NON_POSITIVE,
            host.evaluateRect(RectFormInput(30.0, 0.0, 1.0, 4)).code)
        assertEquals(FormCode.WIDTH_NON_FINITE,
            host.evaluateRect(RectFormInput(30.0, Double.NaN, 1.0, 4)).code)
        assertEquals(FormCode.THICKNESS_EATS_INTERIOR,
            host.evaluateRect(RectFormInput(3.0, 3.0, 2.0, 4)).code)
        assertEquals(FormCode.TOWERS_NEGATIVE,
            host.evaluateRect(RectFormInput(30.0, 20.0, 1.0, -1)).code)
        assertEquals(FormCode.TOWERS_OVER_CAP,
            host.evaluateRect(RectFormInput(30.0, 20.0, 1.0, 9)).code)
    }

    @Test
    fun `square derived footprint ratios perimeter band`() {
        val input = FormInput(20.0, 1.0, 4)
        val out = host.evaluateSquare(input)
        val derived = stats.deriveSquare(out, input)
        assertEquals(76.0, derived.wallFootprint, 1e-9)
        assertEquals(0.05, derived.thicknessRatio, 1e-9)
        assertEquals(1.0, derived.coverageRatio, 1e-9)
        assertEquals(90.0, derived.meanAnglePerTower, 1e-9)
        assertEquals(80.0, derived.perimeter, 1e-9)
        assertEquals(SizeBand.MEDIUM, derived.sizeBand)
    }

    @Test
    fun `compare area wall density closed coverage`() {
        val square = host.evaluateSquare(FormInput(20.0, 1.0, 4))
        val rect = host.evaluateRect(RectFormInput(30.0, 20.0, 1.0, 4))
        assertEquals(-200.0, stats.compareArea(square, rect), 1e-9)
        assertEquals(480.0 / 76.0, stats.wallDensity(square), 1e-9)
        assertTrue(stats.isCoverageClosed(square))
        assertFalse(stats.isCoverageClosed(host.evaluateSquare(FormInput(20.0, 1.0, 2))))
    }

    @Test
    fun `size bands small medium huge boundaries`() {
        assertEquals(SizeBand.SMALL,
            stats.deriveSquare(host.evaluateSquare(FormInput(8.0, 0.5, 1)), FormInput(8.0, 0.5, 1)).sizeBand)
        assertEquals(SizeBand.HUGE,
            stats.deriveSquare(host.evaluateSquare(FormInput(40.0, 1.0, 4)), FormInput(40.0, 1.0, 4)).sizeBand)
    }
}
