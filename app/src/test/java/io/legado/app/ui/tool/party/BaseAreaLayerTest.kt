package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 根据地变迁图层验收：年代窗口、多边形坐标装载、按年分组、缺年代 / 空多边形挡下。
 * 规格：D19 ②；路线 §7.2 缺年代键契约层挡下。
 */
class BaseAreaLayerTest {

    private fun area(year: Int, id: String, withRing: Boolean = true): Map<String, Any?> = mapOf(
        "id" to id,
        "name" to "测试根据地",
        "year" to year,
        "geometry" to if (withRing) {
            mapOf(
                "type" to "Polygon",
                "coordinates" to listOf(
                    listOf(listOf(114.48, 26.57), listOf(114.38, 26.77), listOf(114.48, 26.57)),
                ),
            )
        } else {
            emptyMap<String, Any?>()
        },
        "source" to "S1",
    )

    @Test
    fun `装载多边形并按年份分组`() {
        val bundle = BaseAreaLayer.parse(listOf(area(1935, "a-1935"), area(1937, "a-1937")))
        assertEquals(2, bundle.areas.size)
        assertEquals(0, bundle.rejected)
        assertEquals(listOf(1935, 1937), BaseAreaLayer.byYear(bundle.areas).keys.toList())
        assertEquals(1, BaseAreaLayer.areasAtYear(bundle.areas, 1937).size)
    }

    @Test
    fun `年代窗口外根据地挡下`() {
        val bundle = BaseAreaLayer.parse(listOf(area(1920, "a-old"), area(1955, "a-new")))
        assertTrue(bundle.areas.isEmpty())
        assertEquals(2, bundle.rejected)
    }

    @Test
    fun `空多边形条目挡下不进渲染通道`() {
        val bundle = BaseAreaLayer.parse(listOf(area(1935, "a-empty", withRing = false)))
        assertTrue(bundle.areas.isEmpty())
        assertEquals(1, bundle.rejected)
    }
}
