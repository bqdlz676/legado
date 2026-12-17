package io.legado.app.help.person

/**
 * 人物一生行迹点位（规格切片-04 §3 person_route）。
 *
 * 一条 = 某人物某年到过的一处地点；模型与平台无关，可进纯 JVM 单测。
 *
 * @param placeName 地名展示名（ canonical 名 / 原文地名，由 Provider 层归并）。
 * @param lat       纬度 WGS84；Provider 层只放行可落点点位，缺坐标的记录不进列表。
 * @param lng       经度 WGS84。
 * @param year      公元年，负数 = 公元前；与档案生卒年同口径，不猜约数。
 * @param event     事迹短句，如「出生」「任左徒」「流放汉北」「自沉汨罗」。
 * @param source    出处（CBDB 官职记录 / 列传文本 / 辞典条目），无载为 null。
 */
data class PersonRoutePoint(
    val placeName: String,
    val lat: Double,
    val lng: Double,
    val year: Int,
    val event: String,
    val source: String? = null,
)

/**
 * 人物行迹纯函数集（排序 / 年份过滤 / 段高亮 / 地名去重 / 投影）。
 *
 * 全部不引 Android / Compose 类型，装配层与渲染层共用同一口径；几何只做等经纬度示意投影，
 * 不接真实地图 SDK。空表、坏坐标、单点等边界一律回落安全值，不抛、不塞假数据。
 */
object PersonRoute {

    /** 按年份升序；同年保持传入原顺序（Kotlin sortedBy 稳定）。 */
    fun sortedByYear(points: List<PersonRoutePoint>): List<PersonRoutePoint> =
        points.sortedBy { it.year }

    /**
     * 闭区间年份过滤；[fromYear] / [toYear] 为 null 表示该侧不限。
     * 为什么闭区间：时间轴两端贴出生年 / 卒年，端点年份的点位必须留在高亮段内。
     */
    fun filterByYearRange(
        points: List<PersonRoutePoint>,
        fromYear: Int?,
        toYear: Int?,
    ): List<PersonRoutePoint> = points.filter { p ->
        (fromYear == null || p.year >= fromYear) && (toYear == null || p.year <= toYear)
    }

    /**
     * 已行进段点索引：时间轴滑到 [pivotYear] 时，该年及以前到过的点落入朱砂段。
     *
     * [pivotYear] 为 null（未拖动 / 空表）返回空集，全段保持暖金；索引基于传入列表顺序，
     * 调用方须先经 [sortedByYear] 排序，避免乱序列表下高亮错位。
     */
    fun elapsedPointIndices(points: List<PersonRoutePoint>, pivotYear: Int?): Set<Int> {
        if (pivotYear == null) return emptySet()
        return points.withIndex()
            .filter { it.value.year <= pivotYear }
            .map { it.index }
            .toSet()
    }

    /** 相邻两点同属已行进段时该段连线落朱砂；任一端未到则仍暖金。 */
    fun isEdgeElapsed(elapsed: Set<Int>, fromIndex: Int, toIndex: Int): Boolean =
        fromIndex in elapsed && toIndex in elapsed

    /**
     * 去重地名：按首次出现顺序保留，首尾空白归一化；空名不计入。
     * 为什么只按名称归一：行迹列表用于「全部地名」跳转，同名异地在现有地名库未挂坐标前
     * 不做二次消歧，避免把两个撞称地点合成一个点位。
     */
    fun distinctPlaces(points: List<PersonRoutePoint>): List<String> {
        val seen = HashSet<String>()
        val out = mutableListOf<String>()
        points.forEach { p ->
            val key = p.placeName.trim()
            if (key.isEmpty() || !seen.add(key)) return@forEach
            out += key
        }
        return out
    }

    /** 年份展示文案：负数公元前显「前N」；公元年直出数值。 */
    fun yearLabel(year: Int): String = if (year < 0) "前${-year}" else "$year"

    /** 点位经纬度包围盒；空表 / 全部坐标越界返回 null（投影层走兜底，不崩、不白屏）。 */
    fun fitBounds(points: List<PersonRoutePoint>): RouteBounds? {
        val valid = points.filter { it.lat in -90.0..90.0 && it.lng in -180.0..180.0 }
        if (valid.isEmpty()) return null
        return RouteBounds(
            minLat = valid.minOf { it.lat },
            maxLat = valid.maxOf { it.lat },
            minLng = valid.minOf { it.lng },
            maxLng = valid.maxOf { it.lng },
        )
    }

    /** 投影包围盒；经 / 纬跨为零（单点或同经线纬线）时内部补微小跨度，防投影除零。 */
    data class RouteBounds(
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double,
    ) {
        internal val lngSpan: Double
            get() = (maxLng - minLng).let { if (it <= 1e-9) 1e-9 else it }

        internal val latSpan: Double
            get() = (maxLat - minLat).let { if (it <= 1e-9) 1e-9 else it }
    }

    /** 投影结果（纯数值对，不引 Compose Offset，便于 JVM 单测）。 */
    data class Projected(val x: Float, val y: Float)

    /**
     * 等经纬度示意投影（北朝上）：经度线性映射 x，纬度线性映射 y（纬度越高 y 越小）。
     *
     * @param width  画布宽 px；@param height 画布高 px；@param padPx 四周留边 px。
     * 画布非法 / 无包围盒时返回 null，由渲染层落空态兜底。
     */
    fun project(
        point: PersonRoutePoint,
        bounds: RouteBounds,
        width: Float,
        height: Float,
        padPx: Float,
    ): Projected? {
        if (width <= 0f || height <= 0f) return null
        val innerW = (width - padPx * 2f).coerceAtLeast(1f)
        val innerH = (height - padPx * 2f).coerceAtLeast(1f)
        val x = padPx + ((point.lng - bounds.minLng) / bounds.lngSpan * innerW).toFloat()
        val y = padPx + ((bounds.maxLat - point.lat) / bounds.latSpan * innerH).toFloat()
        return Projected(x, y)
    }
}
