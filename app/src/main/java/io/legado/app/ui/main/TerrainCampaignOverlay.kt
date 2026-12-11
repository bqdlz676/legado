package io.legado.app.ui.main

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import io.legado.app.core.campaign.supply2.Route
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.map.crossing.engine.CampaignJsonParser

/**
 * 战役瓦片层标注点类型：补丁中心 / 军队棋子 / 歼击目标。
 */
enum class CampaignMarkerKind {
    /** 战役焦点中心（terrainFocus.center）。 */
    CENTER,

    /** 在册军队棋子（armies[].initialPos 可落点位）。 */
    ARMY,

    /** 战役胜负目标（victory.target 对应军队），加金环强调。 */
    OBJECTIVE,
}

/**
 * 战役标注点（不可变快照；坐标十进制度，纬北正南负、经东正西负）。
 *
 * @param kind 标注类型
 * @param lat 纬度（度，[-90,90]）
 * @param lng 经度（度，[-180,180]）
 * @param sideId 阵营标识（对齐 sides[].id）；中心标注留空串
 * @param sideOrdinal 阵营在 sides 表内的序号（0 起）；势力色按序号在统一 token 表内确定性取色
 * @param label 可读名（中心 = 战役标题，棋子 = 军队名）
 */
data class CampaignMarker(
    val kind: CampaignMarkerKind,
    val lat: Double,
    val lng: Double,
    val sideId: String,
    val sideOrdinal: Int,
    val label: String,
)

/**
 * 行军路线途经点（不可变快照；[label] 为站点可读名，缺记为 null，不补默认站名）。
 *
 * @param lat 纬度（度）
 * @param lng 经度（度）
 * @param label 站点名（from / via / to 回灌）；无可记名时 null
 */
data class CampaignWaypoint(
    val lat: Double,
    val lng: Double,
    val label: String?,
)

/**
 * 行军路线折线（不可变快照）。
 *
 * 〔真实数据口径〕折线站点全部来自打包资产 `map/campaigns/routes.tsv`（build-routes.py 生成，
 * WGS-84 [经度,纬度]）；桥接层不造途经点、不补默认折线段。站点 <2 或坐标非法的路线整条丢弃，
 * 落到缺数据口径，不画假线。
 *
 * @param routeId 路线标识（routes.tsv route_id）
 * @param sideId 阵营标识；空串表示路线未登记阵营
 * @param sideOrdinal 阵营序号；未登记阵营取 -1，渲染层回落中性 token
 * @param retreat 是否断粮 / 退却路线（tsv retreat 列登记）；退却线走虚线口径
 * @param waypoints 有序途经点（按 seq 升序）
 */
data class CampaignRoute(
    val routeId: String,
    val sideId: String,
    val sideOrdinal: Int,
    val retreat: Boolean,
    val waypoints: List<CampaignWaypoint>,
)

/**
 * 战役层装配结果（sealed 两态；恒非 null，不抛穿透）。
 * - [Ready]：取到真实战役记录并产出可落点位标注与行军路线；[degraded] / [warnings] 透传解析侧降级留痕。
 * - [NoData]：无战役标识 / 记录缺件 / 未收录 / 解析失败 / 无任何可落点位； reasons 为可读兜底文案，
 *   上层按缺数据标注，绝不编造点位。
 */
sealed interface CampaignOverlayOutcome {
    data class Ready(
        val title: String,
        val era: String,
        val markers: List<CampaignMarker>,
        val routes: List<CampaignRoute>,
        val degraded: Boolean,
        val warnings: List<String>,
    ) : CampaignOverlayOutcome

    data class NoData(val reason: String) : CampaignOverlayOutcome
}

/**
 * 战役瓦片层 · app 侧数据桥接（ui/main 独占；core 内部实现一行不改）。
 *
 * 〔真实数据口径〕战役记录取自打包资产 `map/campaigns.js`（window.CAMPAIGNS 注册表），
 * 经 crossing 公开解析器 [CampaignJsonParser] 归一；行军折线取自 `map/campaigns/routes.tsv`。
 * 阵营 / 军队 / 目标 / 途经点元数据全部来自上述记录，桥接层不造坐标、不补默认点位。
 * `initialPos` 缺记 / 非法的军队不画棋子，落到缺数据标注口径；路线站点 <2 或坐标非法整条丢弃。
 *
 * 〔兜底分层〕
 *  - 记录文件缺件 / 解析失败 / 战役未收录：[NoData]，文案如实说明缺哪一环；
 *  - 记录在册但无任何可落点位：[NoData]「无可落点位标注」；
 *  - 解析器降级（字段残缺给默认值）：仍出 [Ready]，`degraded=true` 并透传 warnings，由界面留痕；
 *  - 战役在册但 routes.tsv 无该 slug 折线：[Ready] 内 `routes` 为空表，界面显式标注「无路线数据」，
 *    不补假折线。
 *
 * 〔线程口径〕纯读取 + 纯解析，调用方在后台调度执行；本件不持协程作用域、不读时钟。
 */
object TerrainCampaignOverlay {

    /** 战役注册表资产路径（相对 assets 根）；与 BattleActivity 同一来源。 */
    private const val CAMPAIGNS_ASSET: String = "map/campaigns.js"

    /** 行军路线折线资产路径（相对 assets 根）；站点坐标 WGS-84 [经度,纬度]。 */
    private const val ROUTES_ASSET: String = "map/campaigns/routes.tsv"

    /** tsv 列序（与 build-routes.py 表头逐字对齐）：route_id, battle_slug, side, from, to, via, seq, coord … */
    private const val COL_ROUTE_ID: Int = 0
    private const val COL_SLUG: Int = 1
    private const val COL_SIDE: Int = 2
    private const val COL_FROM: Int = 3
    private const val COL_TO: Int = 4
    private const val COL_VIA: Int = 5
    private const val COL_SEQ: Int = 6
    private const val COL_COORD: Int = 7
    private const val COL_RETREAT: Int = 13

    /** 退却路线标记：tsv retreat 列非空即登记为退却线。 */
    private const val RETREAT_TAG: String = "retreat"

    /**
     * 装配战役层标注与行军路线。
     * @param campaignId 战役 slug；空 / 空白按未指定战役落 [NoData]
     * @return [Ready] 标注表 + 路线表；[NoData] 缺数据原因（不外抛异常）
     */
    fun load(campaignId: String?): CampaignOverlayOutcome {
        val slug = campaignId?.trim().orEmpty()
        if (slug.isEmpty()) return CampaignOverlayOutcome.NoData("未指定战役，战役层无真实数据可出图")

        val raw = runCatching { DataAssets.readText(CAMPAIGNS_ASSET) }.getOrNull()
            ?: return CampaignOverlayOutcome.NoData("战役记录文件缺失，战役层暂不可用")

        val member = runCatching {
            val json = raw.substringAfter("window.CAMPAIGNS =", "").trim().removeSuffix(";").trim()
            if (json.isEmpty()) return@runCatching null
            JsonParser.parseString(json).asJsonObject.getAsJsonObject(slug)
        }.getOrNull() ?: return CampaignOverlayOutcome.NoData("未收录战役「$slug」，战役层无真实点位")

        val def = runCatching { CampaignJsonParser.parse(member.toString()) }.getOrNull()
            ?: return CampaignOverlayOutcome.NoData("战役记录解析失败，战役层按缺数据兜底")

        val sideOrder = def.sides.mapIndexed { index, side -> side.id to index }.toMap()
        val objectiveId = def.victory.target?.takeIf { it.isNotBlank() }

        val markers = ArrayList<CampaignMarker>()

        // 焦点中心：terrainFocus.center 数组 [lng, lat]；非法则不画中心标注。
        member.getAsJsonObject("terrainFocus")?.getAsJsonArray("center")?.let { center ->
            decodePoint(center)?.let { (lat, lng) ->
                markers += CampaignMarker(
                    kind = CampaignMarkerKind.CENTER,
                    lat = lat,
                    lng = lng,
                    sideId = "",
                    sideOrdinal = -1,
                    label = def.title.ifBlank { slug },
                )
            }
        }

        // 军队棋子：initialPos 缺记 / 非法跳过；victory.target 命中者标 OBJECTIVE。
        member.getAsJsonArray("armies")?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val army = el.asJsonObject
            val id = army.get("id")?.asStringOrNull().orEmpty()
            val name = army.get("name")?.asStringOrNull() ?: id
            val sideId = army.get("side")?.asStringOrNull().orEmpty()
            val pos = army.getAsJsonArray("initialPos")?.let { decodePoint(it) } ?: return@forEach
            val kind = if (id.isNotBlank() && id == objectiveId) {
                CampaignMarkerKind.OBJECTIVE
            } else {
                CampaignMarkerKind.ARMY
            }
            markers += CampaignMarker(
                kind = kind,
                lat = pos.first,
                lng = pos.second,
                sideId = sideId,
                sideOrdinal = sideOrder[sideId] ?: sideOrder.size,
                label = name.ifBlank { id },
            )
        }

        val routes = loadRoutes(slug, sideOrder)

        if (markers.isEmpty()) {
            return CampaignOverlayOutcome.NoData("战役记录无可落点位的标注，战役层按缺数据兜底")
        }

        return CampaignOverlayOutcome.Ready(
            title = def.title.ifBlank { slug },
            era = def.era,
            markers = markers,
            routes = routes,
            degraded = def.degraded,
            warnings = def.warnings,
        )
    }

    /**
     * 读 routes.tsv 并按 slug 归集路线折线；站点 <2 / 坐标非法 / 折线退化的路线整条丢弃。
     * 折线里程校验走 core 公开口径 [Route.measure]（不足两点判 invalid），桥接层不自造里程判定。
     */
    private fun loadRoutes(slug: String, sideOrder: Map<String, Int>): List<CampaignRoute> {
        val raw = runCatching { DataAssets.readText(ROUTES_ASSET) }.getOrNull() ?: return emptyList()

        val grouped = LinkedHashMap<String, MutableList<RawRouteRow>>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val cols = trimmed.split("\t")
            if (cols.size <= COL_RETREAT) return@forEach
            if (cols[COL_SLUG] != slug) return@forEach
            val row = RawRouteRow(
                routeId = cols[COL_ROUTE_ID],
                sideId = cols[COL_SIDE].trim(),
                fromName = cols[COL_FROM].trim().ifBlank { null },
                toName = cols[COL_TO].trim().ifBlank { null },
                viaName = cols[COL_VIA].trim().ifBlank { null },
                seq = cols[COL_SEQ].toDoubleOrNull() ?: return@forEach,
                coord = cols[COL_COORD].trim(),
                retreat = cols[COL_RETREAT].trim().equals(RETREAT_TAG, ignoreCase = true),
            )
            grouped.getOrPut(row.routeId) { ArrayList() }.add(row)
        }

        val routes = ArrayList<CampaignRoute>()
        grouped.forEach { (routeId, rows) ->
            val ordered = rows.sortedBy { it.seq }
            val decoded = ordered.map { row -> decodeCoord(row.coord) }
            val waypoints = decoded.mapIndexedNotNull { index, point ->
                point ?: return@mapIndexedNotNull null
                val label = when (index) {
                    0 -> ordered.first().fromName
                    ordered.lastIndex -> ordered.last().toName
                    else -> ordered[index].viaName
                }
                CampaignWaypoint(lat = point.first, lng = point.second, label = label)
            }
            // 折线退化（不足两点 / 重合点列）交 core 里程器判 invalid；invalid 整条不画。
            val pairs = waypoints.map { it.lng to it.lat }
            if (Route.measure(pairs).invalid) return@forEach
            val sideId = ordered.firstOrNull()?.sideId.orEmpty()
            routes += CampaignRoute(
                routeId = routeId,
                sideId = sideId,
                sideOrdinal = sideOrder[sideId] ?: -1,
                retreat = ordered.any { it.retreat },
                waypoints = waypoints,
            )
        }
        return routes
    }

    /**
     * 解码站点坐标串 "lng,lat"；非数 / 非有限 / 越界 / (0,0) → null。
     * 注意解析器模型 Geo 数组序同为 [lng, lat]，此处逐字对齐，不翻转经纬度。
     */
    private fun decodeCoord(coord: String): Pair<Double, Double>? {
        val parts = coord.split(",")
        if (parts.size < 2) return null
        val lng = parts[0].trim().toDoubleOrNull() ?: return null
        val lat = parts[1].trim().toDoubleOrNull() ?: return null
        if (!lat.isFinite() || !lng.isFinite()) return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        // (0,0) 为缺记回落默认点，不是真实站点，显式丢弃，不画到几内亚湾外海。
        if (lat == 0.0 && lng == 0.0) return null
        return lat to lng
    }

    /**
     * 解码坐标数组 [lng, lat]；非数组 / 元素缺数 / 非有限 / 越界 → null（不补 0,0 默认点）。
     * 注意解析器模型 Geo 数组序同为 [lng, lat]，此处逐字对齐，不翻转经纬度。
     */
    private fun decodePoint(arr: JsonArray): Pair<Double, Double>? {
        val lng = arr.getOrNull(0)?.asDoubleOrNull() ?: return null
        val lat = arr.getOrNull(1)?.asDoubleOrNull() ?: return null
        if (!lat.isFinite() || !lng.isFinite()) return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        // (0,0) 为解析器缺记回落默认点，不是真实战役点位，显式丢弃，不画到几内亚湾外海。
        if (lat == 0.0 && lng == 0.0) return null
        return lat to lng
    }

    /** JsonElement 安全取字符串：缺节点 / 非原始值 → null，不强抛。 */
    private fun com.google.gson.JsonElement.asStringOrNull(): String? =
        runCatching { if (isJsonNull) null else asString }.getOrNull()

    /** JsonElement 安全取 Double：缺节点 / 非数值 → null。 */
    private fun com.google.gson.JsonElement.asDoubleOrNull(): Double? =
        runCatching { if (isJsonNull) null else asDouble }.getOrNull()

    /** JsonArray 安全取下标：越界 → null。 */
    private fun JsonArray.getOrNull(index: Int): com.google.gson.JsonElement? =
        if (index in 0 until size()) this[index] else null

    /** tsv 单行原始归集（未校验前的中间态；仅本桥接层内部使用）。 */
    private data class RawRouteRow(
        val routeId: String,
        val sideId: String,
        val fromName: String?,
        val toName: String?,
        val viaName: String?,
        val seq: Double,
        val coord: String,
        val retreat: Boolean,
    )
}
