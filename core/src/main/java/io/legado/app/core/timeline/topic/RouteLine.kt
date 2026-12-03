package io.legado.app.core.timeline.topic

/**
 * 行迹折线：把马克思城市行迹段与长征节点序列归一成折线点序列 + 每段起讫年。
 *
 * 职责边界：本件只出「走哪些点、哪一年起 / 止、哪里断档」的事实快照；地图投影、
 * 连线样式、箭头动画归视觉层。本件纯 JVM：不读盘、不联网、不取时钟随机，文本由
 * 构造缝注入，测试内联样本与生产数据包同一口径。
 *
 * 口径回源：
 * - `assets/topics/marx/routes.json`：`cityRegistry` 12 城 + `routes` 22 段；
 *   端点坐标 null 跳过不画断线，城市登记未核者不生成线段。
 * - `assets/topics/cpc/long_march.json`：`nodes` 82 节点（1934-10 瑞金 → 1936-10
 *   会宁会师）；`segments` 17 段属展示壳，本件按节点序列连段。
 *
 * 〔断档口径〕坐标 null 的节点 / 端点跳过连线，但累计进 [gapNodeCount]；缺年份落
 * null，不补默认年；解析不抛异常穿透。
 */
class RouteLine private constructor(
    /** 全部行迹段：马克思段在前，长征段在后；段内点序即折线走向。 */
    val segments: List<RouteSegment>,
    /** 输入节点总数（马克思按端点槽位计，长征按 nodes 条数计）；供对账。 */
    val nodeCount: Int,
    /** 坐标缺考的节点 / 端点数；断档留痕，不静默丢弃。 */
    val gapNodeCount: Int,
) {

    /** 按专题取段：marx / cpc；未知专题返空表。 */
    fun segmentsOf(topic: String): List<RouteSegment> =
        segments.filter { it.topic == topic }

    /**
     * 取起讫年命中 [year] 的段：从年或止年任一等于该年即命中。
     * 与 [TimelineWindow.at] 同源同值——两侧年份字段取自同一批注入文本，
     * 单测对 1848 年同时回读条目与行迹段做一致性断言。
     */
    fun segmentsAtYear(year: Int): List<RouteSegment> =
        segments.filter { it.fromYear == year || it.toYear == year }

    /** 全部已落年份（去重升序）；供滑条刻度与年份落点对账。 */
    fun segmentYears(): Set<Int> = segments
        .mapNotNull { it.fromYear ?: it.toYear }
        .toSet()
        .sorted()
        .toSet()

    /** 折线点全序列：按段序展开；调用侧投影 / 连线只读本序列。 */
    fun polyline(): List<RoutePoint> = segments.flatMap { it.points }

    companion object {

        /**
         * 文本装配入口：两份路线文本分别注入；任一缺失按空表降级，不抛异常。
         *
         * @param marxRoutes 马克思 routes.json 文本；null / 空白 → 马克思侧空表
         * @param marchNodes 长征 long_march.json 文本；null / 空白 → 长征侧空表
         */
        fun fromTexts(marxRoutes: String?, marchNodes: String?): RouteLine {
            val marx = parseMarxRoutes(JsonMini.parse(marxRoutes))
            val march = parseMarchNodes(JsonMini.parse(marchNodes))
            val gaps = marx.second + march.second
            return RouteLine(
                segments = marx.first + march.first,
                nodeCount = marx.third + march.third,
                gapNodeCount = gaps,
            )
        }

        /** 解析马克思 routes：每段两端点成线；端点坐标先内联、再回 cityRegistry，仍缺考记断档。 */
        private fun parseMarxRoutes(root: Any?): Triple<List<RouteSegment>, Int, Int> {
            val out = mutableListOf<RouteSegment>()
            var gaps = 0
            var slots = 0
            // 城市登记册：行程未核城市在此补坐标；登记册自身缺考的城不生成连线。
            val registry = JsonMini.arr(JsonMini.obj(root)["cityRegistry"]).associate { entry ->
                val r = JsonMini.obj(entry)
                JsonMini.str(r["city"]) to (JsonMini.num(r["lon"]) to JsonMini.num(r["lat"]))
            }
            JsonMini.arr(JsonMini.obj(root)["routes"]).forEach { record ->
                val m = JsonMini.obj(record)
                val fromCity = JsonMini.str(m["from_city"])
                val toCity = JsonMini.str(m["to_city"])
                val fromPoint = RoutePoint(
                    label = fromCity,
                    lon = JsonMini.num(m["from_lon"]) ?: registry[fromCity]?.first,
                    lat = JsonMini.num(m["from_lat"]) ?: registry[fromCity]?.second,
                    year = JsonMini.num(m["year"]).asYear(),
                    month = JsonMini.num(m["month"]).asMonthDay(),
                )
                val toPoint = RoutePoint(
                    label = toCity,
                    lon = JsonMini.num(m["to_lon"]) ?: registry[toCity]?.first,
                    lat = JsonMini.num(m["to_lat"]) ?: registry[toCity]?.second,
                    year = JsonMini.num(m["year"]).asYear(),
                    month = JsonMini.num(m["month"]).asMonthDay(),
                )
                slots += 2
                if (fromPoint.lon == null || fromPoint.lat == null) gaps++
                if (toPoint.lon == null || toPoint.lat == null) gaps++
                out.add(
                    RouteSegment(
                        id = JsonMini.str(m["id"]) ?: "marx-route-${out.size}",
                        topic = "marx",
                        fromPlace = fromPoint.label,
                        toPlace = toPoint.label,
                        fromYear = fromPoint.year,
                        toYear = toPoint.year,
                        points = listOf(fromPoint, toPoint),
                        hasGap = fromPoint.lon == null || fromPoint.lat == null ||
                            toPoint.lon == null || toPoint.lat == null,
                    ),
                )
            }
            return Triple(out, gaps, slots)
        }

        /** 解析长征 nodes：相邻节点成段；节点坐标 null 跳过连线并记断档。 */
        private fun parseMarchNodes(root: Any?): Triple<List<RouteSegment>, Int, Int> {
            val out = mutableListOf<RouteSegment>()
            var gaps = 0
            val nodes = JsonMini.arr(JsonMini.obj(root)["nodes"])
            val points = nodes.map { record ->
                val m = JsonMini.obj(record)
                RoutePoint(
                    label = JsonMini.str(m["place"]),
                    lon = JsonMini.num(m["lon"]),
                    lat = JsonMini.num(m["lat"]),
                    year = yearOf(JsonMini.str(m["date"])),
                    month = JsonMini.num(m["month"]).asMonthDay(),
                )
            }
            points.forEach { if (it.lon == null || it.lat == null) gaps++ }
            for (i in 0 until points.size - 1) {
                val from = points[i]
                val to = points[i + 1]
                out.add(
                    RouteSegment(
                        id = "lm-node-${i + 1}",
                        topic = "cpc",
                        fromPlace = from.label,
                        toPlace = to.label,
                        fromYear = from.year,
                        toYear = to.year,
                        points = listOf(from, to),
                        hasGap = from.lon == null || from.lat == null ||
                            to.lon == null || to.lat == null,
                    ),
                )
            }
            return Triple(out, gaps, points.size)
        }

        /** 日期串取年：`YYYY-MM-DD` 取前四位；缺考 / 畸形返 null。 */
        private fun yearOf(date: String?): Int? {
            if (date == null || date.length < 4) return null
            return date.take(4).toIntOrNull()
        }

        /** 年份收口：非数值返 null。 */
        private fun Double?.asYear(): Int? = this?.toInt()

        /** 月收口：非数值返 null；日字段长征节点未携带，恒不解析。 */
        private fun Double?.asMonthDay(): Int? = this?.toInt()
    }
}

/**
 * 一条行迹段：起讫地点 / 起讫年 / 两端点（含中间点序列占位）/ 是否断档。
 *
 * @param id 段唯一锚点；马克思回源 routes.id，长征按节点序生成
 * @param topic 所属专题：marx / cpc
 * @param fromPlace 起点地名；缺考为 null
 * @param toPlace 终点地名；缺考为 null
 * @param fromYear 段起始年；缺考为 null
 * @param toYear 段终止年；马克思段与起年同年，长征段取相邻节点日期年
 * @param points 折线上的点序列；null 坐标点保留标签、不参与连线
 * @param hasGap 任一端点坐标缺考即为 true；展示层据此不画断线
 */
data class RouteSegment(
    val id: String,
    val topic: String,
    val fromPlace: String?,
    val toPlace: String?,
    val fromYear: Int?,
    val toYear: Int?,
    val points: List<RoutePoint>,
    val hasGap: Boolean,
)

/**
 * 折线上的一个点：地名标签 + 经纬度 + 落点年月。
 *
 * @param label 地名 / 节点名；缺考为 null
 * @param lon 经度；缺考为 null（不打点）
 * @param lat 纬度；缺考为 null（不打点）
 * @param year 落点年；缺考为 null
 * @param month 落点月；缺考为 null
 */
data class RoutePoint(
    val label: String?,
    val lon: Double?,
    val lat: Double?,
    val year: Int?,
    val month: Int?,
)
