package io.legado.app.core.topics.catalog

/**
 * 路线站点归一快照：`long_march.json` 的 `nodes` 与 `routes.json` 的 `routes` 同口径。
 *
 * 缺考口径：坐标任一项取不到记 [lon] / [lat] = null 并标 [noGeo]，站点不丢、不补
 * 推测坐标；名称取不到记 null。本件只出有序站点表，不连线段、不算距离、不做投影。
 */
data class RouteStation(
    /** 输出顺序号，0 起；与文件先后一致。 */
    val order: Int,
    val id: String?,
    val name: String?,
    val lon: Double?,
    val lat: Double?,
    /** 坐标缺考标记：lon 或 lat 任一为 null 即 true。 */
    val noGeo: Boolean,
)

/** 路线装载结论：有序站点表；JSON 本体畸形带偏移与原因。 */
sealed interface RouteResult {
    data class Ok(val stations: List<RouteStation>) : RouteResult
    data class Malformed(val offset: Int, val reason: String) : RouteResult
}

object TopicRoute {

    /** 业务件里站点数组的候选键：长征节点优先，行迹段次之，段壳兜底。 */
    private val ARRAY_KEYS = listOf("nodes", "routes", "segments")

    /** 解析中间行：尚未编号的站点原始四元组。 */
    private data class RawStation(
        val id: String?,
        val name: String?,
        val lon: Double?,
        val lat: Double?,
    )

    /**
     * 装载一份路线文本；null / 空白按空表降级；JSON 畸形返 [RouteResult.Malformed] 不抛。
     */
    fun load(text: String?): RouteResult {
        if (text == null || text.isBlank()) return RouteResult.Ok(emptyList())
        when (val outcome = TopicJson.parse(text)) {
            is JsonOutcome.Malformed ->
                return RouteResult.Malformed(outcome.offset, outcome.reason)
            is JsonOutcome.Ok -> {
                val root = TopicJson.obj(outcome.value)
                val records = ARRAY_KEYS.firstNotNullOfOrNull { key ->
                    (root[key] as? List<Any?>)
                } ?: emptyList()
                val raw = ArrayList<RawStation>()
                val useNodes = root["nodes"] is List<Any?>
                val useRoutes = !useNodes && root["routes"] is List<Any?>
                records.forEach { record ->
                    val obj = TopicJson.obj(record)
                    when {
                        useNodes -> raw += nodeStation(obj)
                        useRoutes -> raw += routeEndpoints(obj)
                        else -> raw += segmentEndpoints(obj)
                    }
                }
                val stations = raw.mapIndexed { index, s ->
                    RouteStation(
                        order = index,
                        id = s.id,
                        name = s.name,
                        lon = s.lon,
                        lat = s.lat,
                        noGeo = s.lon == null || s.lat == null,
                    )
                }
                return RouteResult.Ok(stations)
            }
        }
    }

    /** 长征节点：地点 + 经纬度。 */
    private fun nodeStation(obj: Map<String, Any?>): List<RawStation> = listOf(
        RawStation(
            id = TopicJson.str(obj["id"]),
            name = TopicJson.str(obj["place"]) ?: TopicJson.str(obj["name"]),
            lon = geoNum(obj["lon"]) ?: geoNum(obj["lng"]),
            lat = geoNum(obj["lat"]),
        ),
    )

    /** 行迹段：起、止两个站点分别落位。 */
    private fun routeEndpoints(obj: Map<String, Any?>): List<RawStation> {
        val id = TopicJson.str(obj["id"])
        val from = RawStation(
            id = id,
            name = TopicJson.str(obj["from_city"]) ?: TopicJson.str(obj["fromPlace"]),
            lon = geoNum(obj["from_lon"]) ?: geoNum(obj["fromLng"]),
            lat = geoNum(obj["from_lat"]) ?: geoNum(obj["fromLat"]),
        )
        val to = RawStation(
            id = id,
            name = TopicJson.str(obj["to_city"]) ?: TopicJson.str(obj["toPlace"]),
            lon = geoNum(obj["to_lon"]) ?: geoNum(obj["toLng"]),
            lat = geoNum(obj["to_lat"]) ?: geoNum(obj["toLat"]),
        )
        return listOf(from, to)
    }

    /** 段壳兜底：复用行迹段的起终点口径。 */
    private fun segmentEndpoints(obj: Map<String, Any?>): List<RawStation> = routeEndpoints(obj)

    /** 坐标数值：非有限数记 null，避免 NaN 渗进上层几何判断。 */
    private fun geoNum(value: Any?): Double? {
        val num = TopicJson.num(value) ?: return null
        return if (num.isFinite()) num else null
    }
}
