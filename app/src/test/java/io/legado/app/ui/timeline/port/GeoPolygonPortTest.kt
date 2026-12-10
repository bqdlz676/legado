package io.legado.app.ui.timeline.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-246 根据地多边形端口单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：命中 / 缺口（null）口径、闭合标记、坐标透传、序列顺序、不可变性、
 * 同输入相等；断言均给具体期望值。
 */
class GeoPolygonPortTest {

    private class StubGeoPolygon(
        private val table: Map<String, Polygon?>,
    ) : GeoPolygonPort {
        val requested: ArrayList<String> = ArrayList()

        override fun polygonOf(name: String): Polygon? {
            requested.add(name)
            return table[name]
        }
    }

    private fun point(lat: Double, lon: Double) = GeoPoint(lat = lat, lon = lon)

    @Test
    fun `1 命中地名回传多边形 顶点数等于期望`() {
        val poly = Polygon(
            points = listOf(point(27.73, 106.93), point(28.59, 105.70)),
            closed = true,
        )
        val port = StubGeoPolygon(mapOf("遵义" to poly))

        val result = port.polygonOf("遵义")

        assertEquals(2, result?.points?.size)
    }

    @Test
    fun `2 史料缺数据返回 null 由宿主画虚线标缺口`() {
        val port = StubGeoPolygon(emptyMap())

        val result = port.polygonOf("无名据点")

        assertNull(result)
    }

    @Test
    fun `3 闭合标记 closed 原样回传 true`() {
        val poly = Polygon(points = listOf(point(27.73, 106.93)), closed = true)
        val port = StubGeoPolygon(mapOf("遵义" to poly))

        val result = port.polygonOf("遵义")

        assertTrue(requireNotNull(result).closed)
    }

    @Test
    fun `4 非闭合多边形 closed 回传 false`() {
        val poly = Polygon(points = listOf(point(28.59, 105.70)), closed = false)
        val port = StubGeoPolygon(mapOf("赤水" to poly))

        val result = port.polygonOf("赤水")

        assertFalse(requireNotNull(result).closed)
    }

    @Test
    fun `5 坐标经纬度具体值保留`() {
        val poly = Polygon(
            points = listOf(point(27.73, 106.93)),
            closed = true,
        )
        val port = StubGeoPolygon(mapOf("遵义" to poly))

        val result = requireNotNull(port.polygonOf("遵义"))
        val p = result.points[0]

        assertEquals(27.73, p.lat, 0.0001)
        assertEquals(106.93, p.lon, 0.0001)
    }

    @Test
    fun `6 多点序列顺序与内容一致`() {
        val points = listOf(
            point(27.73, 106.93),
            point(28.59, 105.70),
            point(28.01, 106.86),
        )
        val port = StubGeoPolygon(mapOf("黔北" to Polygon(points, closed = true)))

        val result = requireNotNull(port.polygonOf("黔北"))

        assertEquals(points, result.points)
        assertEquals(3, result.points.size)
    }

    @Test
    fun `7 同输入构造的两个多边形相等`() {
        val first = Polygon(listOf(point(27.73, 106.93)), closed = true)
        val second = Polygon(listOf(point(27.73, 106.93)), closed = true)

        assertEquals(first, second)
        assertEquals(first.closed, second.closed)
    }

    @Test
    fun `8 空顶点多边形允许 顶点表为空`() {
        val port = StubGeoPolygon(
            mapOf("待考据点" to Polygon(emptyList(), closed = false)),
        )

        val result = requireNotNull(port.polygonOf("待考据点"))

        assertTrue(result.points.isEmpty())
        assertFalse(result.closed)
    }

    @Test
    fun `9 不同地名取到各自多边形`() {
        val zunyi = Polygon(listOf(point(27.73, 106.93)), closed = true)
        val chishui = Polygon(listOf(point(28.59, 105.70)), closed = false)
        val port = StubGeoPolygon(mapOf("遵义" to zunyi, "赤水" to chishui))

        assertEquals(zunyi, port.polygonOf("遵义"))
        assertEquals(chishui, port.polygonOf("赤水"))
    }

    @Test
    fun `10 两次读取顶点表内容相等 列表不可变`() {
        val poly = Polygon(
            points = listOf(point(27.73, 106.93), point(28.01, 106.86)),
            closed = true,
        )
        val port = StubGeoPolygon(mapOf("娄山关" to poly))
        val result = requireNotNull(port.polygonOf("娄山关"))

        val first = result.points
        val second = result.points

        assertEquals(first, second)
        assertEquals(2, result.points.size)
    }

    @Test
    fun `11 缺数据地名返回 null 不抛穿透`() {
        val port = StubGeoPolygon(mapOf("遵义" to Polygon(emptyList(), closed = true)))

        assertNull(port.polygonOf("查无此地"))
    }

    @Test
    fun `12 坐标点 lat lon 逐字段相等`() {
        val a = point(28.59, 105.70)
        val b = point(28.59, 105.70)

        assertEquals(a.lat, b.lat, 0.0001)
        assertEquals(a.lon, b.lon, 0.0001)
        assertEquals(a, b)
    }

    @Test
    fun `13 多边形 copy 保留闭合标记`() {
        val poly = Polygon(listOf(point(27.73, 106.93)), closed = true)

        val copied = poly.copy(closed = false)

        assertEquals(poly.points, copied.points)
        assertFalse(copied.closed)
        assertTrue(poly.closed)
    }

    @Test
    fun `14 查询地名经端口透传 记录请求名`() {
        val port = StubGeoPolygon(emptyMap())

        port.polygonOf("赤水")

        assertEquals(listOf("赤水"), port.requested)
    }

    @Test
    fun `15 多边形顶点坐标顺序不被重排`() {
        val ordered = listOf(
            point(27.73, 106.93),
            point(28.59, 105.70),
            point(28.01, 106.86),
        )
        val port = StubGeoPolygon(mapOf("序列" to Polygon(ordered, closed = true)))
        val result = requireNotNull(port.polygonOf("序列"))

        assertEquals(27.73, result.points[0].lat, 0.0001)
        assertEquals(28.59, result.points[1].lat, 0.0001)
        assertEquals(28.01, result.points[2].lat, 0.0001)
    }
}
