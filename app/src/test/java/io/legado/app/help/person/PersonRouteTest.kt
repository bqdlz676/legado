package io.legado.app.help.person

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 人物行迹纯函数 JVM 单测（纯 JVM，不触 Android / Compose）。
 *
 * 被测：[PersonRoute] 排序 / 年份区间过滤 / 已行进段高亮 / 地名去重 / 年份文案 / 包围盒 / 投影。
 * 边界口径：空表、坏坐标、单点、公元前负数年份一律回落安全值，不抛异常。
 */
class PersonRouteTest {

    private fun point(
        place: String,
        year: Int,
        lat: Double = 30.0,
        lng: Double = 110.0,
        event: String = "事迹",
    ) = PersonRoutePoint(
        placeName = place,
        lat = lat,
        lng = lng,
        year = year,
        event = event,
    )

    /** 正常：跨年（含公元前负数）按年份升序，稳定保持同年原顺序。 */
    @Test
    fun sortedByYearAscendingWithNegative() {
        val points = listOf(
            point("郢", -278),
            point("汨罗", -296),
            point("秭归", -340),
            point("郢", -296),
        )
        val sorted = PersonRoute.sortedByYear(points)
        assertEquals(listOf(-340, -296, -296, -278), sorted.map { it.year })
    }

    /** 正常：闭区间过滤，端点年份保留；区间外剔除。 */
    @Test
    fun filterByYearRangeInclusive() {
        val points = listOf(point("a", -300), point("b", -250), point("c", -200))
        val filtered = PersonRoute.filterByYearRange(points, -250, -200)
        assertEquals(listOf(-250, -200), filtered.map { it.year })
    }

    /** 边界：from / to 为 null 表示单侧不限，空表原样回落。 */
    @Test
    fun filterByYearRangeNullBoundsPassthrough() {
        val points = listOf(point("a", 100), point("b", 200))
        assertEquals(points, PersonRoute.filterByYearRange(points, null, null))
        assertEquals(listOf(200), PersonRoute.filterByYearRange(points, 150, null).map { it.year })
        assertEquals(listOf(100), PersonRoute.filterByYearRange(points, null, 150).map { it.year })
        assertTrue(PersonRoute.filterByYearRange(emptyList(), 0, 10).isEmpty())
    }

    /** 正常：pivot 当年及以前的点进已行进集合，之后的点不进。 */
    @Test
    fun elapsedIndicesBeforePivot() {
        val points = listOf(point("a", -340), point("b", -296), point("c", -278))
        val elapsed = PersonRoute.elapsedPointIndices(points, -296)
        assertEquals(setOf(0, 1), elapsed)
    }

    /** 边界：未拖动（pivot 为 null）返回空集，全段保持暖金。 */
    @Test
    fun elapsedIndicesNullPivotEmpty() {
        val points = listOf(point("a", 1), point("b", 2))
        assertTrue(PersonRoute.elapsedPointIndices(points, null).isEmpty())
    }

    /** 正常：相邻两点同属已行进段，该边落朱砂；任一端未到仍暖金。 */
    @Test
    fun edgeElapsedBothEndsRequired() {
        val elapsed = setOf(0, 1)
        assertTrue(PersonRoute.isEdgeElapsed(elapsed, 0, 1))
        assertTrue(PersonRoute.isEdgeElapsed(elapsed, 1, 0))
        assertTrue(!PersonRoute.isEdgeElapsed(elapsed, 1, 2))
        assertTrue(!PersonRoute.isEdgeElapsed(emptySet(), 0, 1))
    }

    /** 正常：地名按首次出现顺序去重，重复名只留首条。 */
    @Test
    fun distinctPlacesDedupePreserveOrder() {
        val points = listOf(
            point("郢", -340),
            point("汉北", -296),
            point("郢", -278),
            point("汨罗", -278),
        )
        assertEquals(listOf("郢", "汉北", "汨罗"), PersonRoute.distinctPlaces(points))
    }

    /** 边界：首尾空白归一后再比对；空名不计入列表。 */
    @Test
    fun distinctPlacesTrimsAndSkipsEmpty() {
        val points = listOf(
            point("  郢 ", 1),
            point("郢", 2),
            point("   ", 3),
        )
        assertEquals(listOf("郢"), PersonRoute.distinctPlaces(points))
    }

    /** 正常：公元前显「前N」，公元年直出数值。 */
    @Test
    fun yearLabelNegativeAndPositive() {
        assertEquals("前340", PersonRoute.yearLabel(-340))
        assertEquals("220", PersonRoute.yearLabel(220))
    }

    /** 边界：空表 / 全部坐标越界，包围盒返回 null，投影层落空态兜底。 */
    @Test
    fun fitBoundsNullOnEmptyOrInvalid() {
        assertNull(PersonRoute.fitBounds(emptyList()))
        val invalid = listOf(point("x", 1, lat = 999.0, lng = 999.0))
        assertNull(PersonRoute.fitBounds(invalid))
    }

    /** 正常：投影落在画布内，北朝上（纬度越高 y 越小），经度越大 x 越大。 */
    @Test
    fun projectWithinBoxNorthUp() {
        val points = listOf(
            point("北", -1, lat = 30.0, lng = 100.0),
            point("南", -1, lat = 20.0, lng = 110.0),
        )
        val bounds = PersonRoute.fitBounds(points)!!
        val north = PersonRoute.project(points[0], bounds, 1000f, 800f, 0f)!!
        val south = PersonRoute.project(points[1], bounds, 1000f, 800f, 0f)!!
        assertEquals(0f, north.x, 1e-4f)
        assertEquals(0f, north.y, 1e-4f)
        assertEquals(1000f, south.x, 1e-4f)
        assertEquals(800f, south.y, 1e-4f)
        assertTrue(north.y < south.y)
        assertTrue(north.x < south.x)
    }

    /** 边界：画布宽高非法时投影返回 null，不抛除零。 */
    @Test
    fun projectNullOnInvalidCanvas() {
        val bounds = PersonRoute.fitBounds(listOf(point("a", 1, lat = 30.0, lng = 110.0)))!!
        assertNull(PersonRoute.project(point("a", 1), bounds, 0f, 800f, 0f))
    }
}
