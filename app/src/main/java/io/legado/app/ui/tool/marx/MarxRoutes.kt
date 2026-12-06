package io.legado.app.ui.tool.marx

/**
 * D18 · 全球行迹（清单 D18 ③：3D 地球仪上马克思暖金实线 / 恩格斯铜虚线两条行迹线，
 * 巴黎 / 布鲁塞尔 / 伦敦交汇点呼吸光晕，点节点竹简信息卡，底部时间轴 1818—1895）。
 *
 * 边界口径：D18 只供坐标 / 年份 / 人名数据；地球仪 / 贴线渲染归 D17 地图壳（路线 §4.2），
 * 本层不画地球、不持有壳内相机 / 手势状态。坐标脏数据在装载期挡下，不把断线交给壳渲染。
 */
object MarxRoutes {

    /** 线型 wire 位：具体色值由视图层取既有设计 token，本模块不落裸色字面量。 */
    const val STYLE_MARX_SOLID = "solid-warm-gold"
    const val STYLE_ENGELS_DASHED = "dashed-bronze"

    /** 一条人物行迹线。 */
    data class RouteLine(
        val person: MarxPerson,
        val style: String,
        val points: List<MarxRoutePoint>,
    )

    /** 装载结果：双线 + 两人共同到过的交汇地名 + 被坐标闸门挡下的点数。 */
    data class Result(
        val lines: List<RouteLine>,
        val crossPoints: List<String>,
        val droppedPoints: Int,
    )

    /** 坐标合法性：经纬度同时存在、为有限值，且落在地球经纬度域内。 */
    fun isValidCoord(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (!lat.isFinite() || !lng.isFinite()) return false
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }

    /**
     * 底部时间轴选年过滤（清单 D18 ③：1818—1895 轴上选年，高亮当年前后在住行迹点）。
     * 无年份点（fromYear/toYear 皆 null）视为常年在列，不被选年滤掉；纯函数，JVM 可测。
     *
     * 年份口径：双端齐备按闭区间 `from <= year <= to` 命中；仅起年或仅止年视为锚点单年，
     * 只在该锚点年命中，缺端不外推成开放区间（起止年无出处时留 null，见 unresolved route-year）。
     */
    fun activeInYear(points: List<MarxRoutePoint>, year: Int?): List<MarxRoutePoint> {
        if (year == null) return points
        return points.filter { point ->
            val from = point.fromYear
            val to = point.toYear
            when {
                from == null && to == null -> true
                from != null && to != null -> from <= year && to >= year
                from != null -> year == from
                else -> year == to
            }
        }
    }

    fun build(points: List<MarxRoutePoint>): Result {
        val valid = points.filter { isValidCoord(it.lat, it.lng) }
        val dropped = points.size - valid.size

        val lines = MarxPerson.entries.map { person ->
            val style = if (person == MarxPerson.MARX) STYLE_MARX_SOLID else STYLE_ENGELS_DASHED
            RouteLine(person, style, valid.filter { it.person == person })
        }

        val placesByPerson = lines.associate { line ->
            line.person to line.points.map { it.place }.toSet()
        }
        val marxPlaces = placesByPerson[MarxPerson.MARX].orEmpty()
        val engelsPlaces = placesByPerson[MarxPerson.ENGELS].orEmpty()
        val cross = (marxPlaces intersect engelsPlaces).sorted()

        return Result(lines, cross, dropped)
    }
}
