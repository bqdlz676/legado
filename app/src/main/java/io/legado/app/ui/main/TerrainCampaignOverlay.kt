package io.legado.app.ui.main

import com.google.gson.JsonArray
import com.google.gson.JsonParser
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
 * @param label 可读名（中心 = 战役标题，棋子 = 军队名）
 * @param colorHex 阵营色（#RRGGBB）；缺色回落钢蓝
 */
data class CampaignMarker(
    val kind: CampaignMarkerKind,
    val lat: Double,
    val lng: Double,
    val sideId: String,
    val label: String,
    val colorHex: String,
)

/**
 * 战役层装配结果（sealed 两态；恒非 null，不抛穿透）。
 * - [Ready]：取到真实战役记录并产出可落点位标注；[degraded] / [warnings] 透传解析侧降级留痕。
 * - [NoData]：无战役标识 / 记录缺件 / 未收录 / 解析失败 / 无任何可落点位； reasons 为可读兜底文案，
 *   上层按缺数据标注，绝不编造点位。
 */
sealed interface CampaignOverlayOutcome {
    data class Ready(
        val title: String,
        val era: String,
        val markers: List<CampaignMarker>,
        val degraded: Boolean,
        val warnings: List<String>,
    ) : CampaignOverlayOutcome

    data class NoData(val reason: String) : CampaignOverlayOutcome
}

/**
 * 战役瓦片层 · app 侧数据桥接（ui/main 独占；core 内部实现一行不改）。
 *
 * 〔真实数据口径〕战役记录取自打包资产 `map/campaigns.js`（window.CAMPAIGNS 注册表），
 * 经 crossing 公开解析器 [CampaignJsonParser] 归一；阵营 / 军队 / 目标元数据全部来自该记录，
 * 桥接层不造坐标、不补默认点位。`initialPos` 缺记 / 非法的军队不画棋子，落到缺数据标注口径。
 *
 * 〔兜底分层〕
 *  - 记录文件缺件 / 解析失败 / 战役未收录：[NoData]，文案如实说明缺哪一环；
 *  - 记录在册但无任何可落点位：[NoData]「无可落点位标注」；
 *  - 解析器降级（字段残缺给默认值）：仍出 [Ready]，`degraded=true` 并透传 warnings，由界面留痕。
 *
 * 〔线程口径〕纯读取 + 纯解析，调用方在后台调度执行；本件不持协程作用域、不读时钟。
 */
object TerrainCampaignOverlay {

    /** 战役注册表资产路径（相对 assets 根）；与 BattleActivity 同一来源。 */
    private const val CAMPAIGNS_ASSET: String = "map/campaigns.js"

    /** 阵营缺色回落：钢蓝（与沙盘既有阵营色同口径），不随阵营id猜色。 */
    private const val FALLBACK_COLOR: String = "#3C5C6E"

    /**
     * 装配战役层标注。
     * @param campaignId 战役 slug；空 / 空白按未指定战役落 [NoData]
     * @return [Ready] 标注表；[NoData] 缺数据原因（不外抛异常）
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

        val sideColor = def.sides.associate { it.id to (it.colorRaw ?: FALLBACK_COLOR) }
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
                    label = def.title.ifBlank { slug },
                    colorHex = FALLBACK_COLOR,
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
                label = name.ifBlank { id },
                colorHex = sideColor[sideId] ?: FALLBACK_COLOR,
            )
        }

        if (markers.isEmpty()) {
            return CampaignOverlayOutcome.NoData("战役记录无可落点位的标注，战役层按缺数据兜底")
        }

        return CampaignOverlayOutcome.Ready(
            title = def.title.ifBlank { slug },
            era = def.era,
            markers = markers,
            degraded = def.degraded,
            warnings = def.warnings,
        )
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
}
