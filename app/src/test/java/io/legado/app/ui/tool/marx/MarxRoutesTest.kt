package io.legado.app.ui.tool.marx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D18 全球行迹验收：坐标域校验、双线线型分流、两人交汇点识别。
 * 规格：D18 ③；脏坐标装载期挡下，不把断线交给 D17 壳渲染（路线 §7.3）。
 */
class MarxRoutesTest {

    @Test
    fun `非法坐标与空坐标被挡下并计数`() {
        val points = listOf(
            MarxRoutePoint(MarxPerson.MARX, "特里尔", 49.7567, 6.6414, 1818, null),
            MarxRoutePoint(MarxPerson.MARX, "波恩", null, null, null, null),
            MarxRoutePoint(MarxPerson.MARX, "越纬", 95.0, 20.0, null, null),
            MarxRoutePoint(MarxPerson.ENGELS, "曼彻斯特", 53.48, -2.24, null, null),
        )
        val result = MarxRoutes.build(points)

        assertEquals(2, result.droppedPoints)
        val marxLine = result.lines.first { it.person == MarxPerson.MARX }
        val engelsLine = result.lines.first { it.person == MarxPerson.ENGELS }
        assertEquals(1, marxLine.points.size)
        assertEquals(1, engelsLine.points.size)
    }

    @Test
    fun `双线线型 马克思暖金实线 恩格斯铜虚线`() {
        val result = MarxRoutes.build(
            listOf(
                MarxRoutePoint(MarxPerson.MARX, "伦敦", 51.5, -0.12, null, null),
                MarxRoutePoint(MarxPerson.ENGELS, "伦敦", 51.5, -0.12, null, null),
            )
        )
        val marxLine = result.lines.first { it.person == MarxPerson.MARX }
        val engelsLine = result.lines.first { it.person == MarxPerson.ENGELS }
        assertEquals(MarxRoutes.STYLE_MARX_SOLID, marxLine.style)
        assertEquals(MarxRoutes.STYLE_ENGELS_DASHED, engelsLine.style)
    }

    @Test
    fun `两人共同到过的地名判为交汇点`() {
        val result = MarxRoutes.build(
            listOf(
                MarxRoutePoint(MarxPerson.MARX, "巴黎", 48.85, 2.35, null, null),
                MarxRoutePoint(MarxPerson.MARX, "布鲁塞尔", 50.85, 4.35, null, null),
                MarxRoutePoint(MarxPerson.ENGELS, "巴黎", 48.85, 2.35, null, null),
                MarxRoutePoint(MarxPerson.ENGELS, "巴门", 51.27, 7.21, null, null),
            )
        )
        assertEquals(listOf("巴黎"), result.crossPoints)
    }

    @Test
    fun `选年过滤 只留当年前后在住 无年份点常年在列`() {
        val points = listOf(
            MarxRoutePoint(MarxPerson.MARX, "特里尔", 49.7, 6.6, 1818, null),
            MarxRoutePoint(MarxPerson.MARX, "布鲁塞尔", 50.8, 4.3, 1845, 1848),
            MarxRoutePoint(MarxPerson.MARX, "伦敦", 51.5, -0.1, 1849, 1883),
            MarxRoutePoint(MarxPerson.MARX, "波恩", null, null, null, null),
        )

        val in1846 = MarxRoutes.activeInYear(points, 1846)
        assertEquals(setOf("布鲁塞尔", "波恩"), in1846.map { it.place }.toSet())
        assertEquals(4, MarxRoutes.activeInYear(points, null).size)
    }

    @Test
    fun `行迹点出处与许可解析入库`() {
        val point = MarxRoutePoint.fromMap(
            mapOf(
                "person" to "marx",
                "place" to "伦敦",
                "lat" to 51.5,
                "lng" to -0.12,
                "source" to "S1",
                "license" to "DBPEDIA-BYSA",
            )
        )
        assertEquals("S1", point?.source)
        assertEquals("DBPEDIA-BYSA", point?.license)
    }

    @Test
    fun `坐标判定边界 赤道与极点域内通过 域外拒绝`() {
        assertTrue(MarxRoutes.isValidCoord(0.0, 0.0))
        assertTrue(MarxRoutes.isValidCoord(90.0, 180.0))
        assertTrue(MarxRoutes.isValidCoord(-90.0, -180.0))
        assertTrue(!MarxRoutes.isValidCoord(90.1, 0.0))
        assertTrue(!MarxRoutes.isValidCoord(null, 10.0))
    }
}
