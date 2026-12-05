package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GeoPolygon] 凸包 / 球面面积 / 射线法命中单测（纯 JVM，只用 org.junit）。
 * 覆盖：方形凸包坐标与已知面积、共线退化、边上点判定、空 / 单点 / 两点面积为零、
 * 跨经线不崩、内外点判定。面积参考值由同口径 Python 参考实现预演锁定。
 */
class GeoPolygonTest {

    private val square = listOf(
        LatLng(0.0, 0.0),
        LatLng(0.0, 1.0),
        LatLng(1.0, 1.0),
        LatLng(1.0, 0.0),
    )

    @Test
    fun `方形凸包按逆时针回包络坐标`() {
        // 红点：转向 / 去重错了，回包顺序或坐标与期望不符，逐点断言红。
        val hull = GeoPolygon.convexHull(square)
        val expected = listOf(
            LatLng(0.0, 0.0),
            LatLng(1.0, 0.0),
            LatLng(1.0, 1.0),
            LatLng(0.0, 1.0),
        )
        assertEquals(expected, hull)
    }

    @Test
    fun `正方形球面面积为参考预演值 km2`() {
        // 红点：公式 / 半径用错，面积偏离参考值 1e-3 km² 即红。
        val area = GeoPolygon.sphericalAreaKm2(square)
        assertEquals(12363.718145180046, area, 1e-3)
    }

    @Test
    fun `共线序列只留两端极值点面积记零`() {
        // 红点：共线中点留在凸包内，或退化面积非零，断言红。
        val collinear = listOf(
            LatLng(0.0, 0.0),
            LatLng(0.5, 0.5),
            LatLng(1.0, 1.0),
        )
        assertEquals(
            listOf(LatLng(0.0, 0.0), LatLng(1.0, 1.0)),
            GeoPolygon.convexHull(collinear),
        )
        assertEquals(0.0, GeoPolygon.sphericalAreaKm2(collinear), 1e-12)
    }

    @Test
    fun `边上点按闭边界口径判为内部`() {
        // 红点：边界点被排除，或落边判定失效，断言红。
        val triangle = listOf(LatLng(0.0, 0.0), LatLng(1.0, 0.0), LatLng(0.0, 1.0))
        val edgePoint = LatLng(0.5, 0.5)
        assertTrue(GeoPolygon.isOnBoundary(edgePoint, triangle))
        assertTrue(GeoPolygon.contains(triangle, edgePoint))
    }

    @Test
    fun `空集单点两点退化面积记零`() {
        // 红点：退化输入抛异常或面积非零，断言红。
        assertTrue(GeoPolygon.convexHull(emptyList()).isEmpty())
        assertEquals(0.0, GeoPolygon.sphericalAreaKm2(emptyList()), 1e-12)

        val single = listOf(LatLng(5.0, 5.0))
        assertEquals(single, GeoPolygon.convexHull(single))
        assertEquals(0.0, GeoPolygon.sphericalAreaKm2(single), 1e-12)

        val two = listOf(LatLng(0.0, 0.0), LatLng(1.0, 1.0))
        assertEquals(two, GeoPolygon.convexHull(two))
        assertEquals(0.0, GeoPolygon.sphericalAreaKm2(two), 1e-12)
    }

    @Test
    fun `跨日期变更线多边形不崩溃面积有限`() {
        // 〔口径〕跨 ±180° 经线本件不拆分归一，结果可能失真；本只守「不抛异常、面积有限非负」。
        val crossing = listOf(
            LatLng(0.0, -179.0),
            LatLng(1.0, -179.0),
            LatLng(1.0, 179.0),
            LatLng(0.0, 179.0),
        )
        val area = GeoPolygon.sphericalAreaKm2(crossing)
        assertTrue(area >= 0.0)
        assertTrue(area.isFinite())
        assertFalse(GeoPolygon.contains(emptyList(), LatLng(0.0, 0.0)))
    }

    @Test
    fun `射线法命中内部点排除外部点`() {
        // 红点：穿越计数方向反了，内外点断言红。
        val triangle = listOf(LatLng(0.0, 0.0), LatLng(1.0, 0.0), LatLng(0.0, 1.0))
        assertTrue(GeoPolygon.contains(triangle, LatLng(0.3, 0.3)))
        assertFalse(GeoPolygon.contains(triangle, LatLng(0.8, 0.8)))
    }
}
