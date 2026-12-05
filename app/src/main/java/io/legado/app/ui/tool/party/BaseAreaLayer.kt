package io.legado.app.ui.tool.party

/**
 * D19 · 根据地变迁图层（清单 D19 ②：1927—1949 逐年多边形，铜 / 朱砂贴地形；
 * 滑色块随年变，右上年份标签）。
 *
 * 边界：多边形矢量 + 年代 + 色块档数据交 D17 壳渲染；本层只做装载 / 年代分组 / 坐标合法性校验。
 * 缺年代键的条目契约层挡下，不进渲染通道（路线 §7.2）。
 */
object BaseAreaLayer {

    const val YEAR_FLOOR = 1927
    const val YEAR_CEIL = 1949

    data class Bundle(
        val areas: List<BaseArea>,
        val rejected: Int,
    )

    fun parse(rawAreas: List<Any?>): Bundle {
        val areas = mutableListOf<BaseArea>()
        var rejected = 0
        rawAreas.forEach { raw ->
            val area = BaseArea.fromMap(raw as? Map<String, Any?> ?: return@forEach)
            if (area == null) { rejected++; return@forEach }
            if (area.year !in YEAR_FLOOR..YEAR_CEIL) { rejected++; return@forEach }
            if (area.ring.isEmpty()) { rejected++; return@forEach }
            areas.add(area)
        }
        return Bundle(areas, rejected)
    }

    fun byYear(areas: List<BaseArea>): Map<Int, List<BaseArea>> =
        areas.groupBy { it.year }.toSortedMap()

    fun areasAtYear(areas: List<BaseArea>, year: Int): List<BaseArea> =
        areas.filter { it.year == year }
}
