package io.legado.app.ui.tool.party

/**
 * D19 党史研究工具 · 纯 JVM 不可变模型层（规格：`docs/问题清单.md` D19 行；
 * 路线：`docs/路线-D19-党史.md` §4）。
 *
 * 分层口径：本层只描述事件 / 根据地 / 长征段 / 会议 / 人物关系数据，不持 Context、
 * 不碰渲染线程；人物网复用 D14 Node/Edge/Graph（F-10），多边形 / 箭头渲染交 D17 壳。
 *
 * 合规口径（路线 §7.3）：每条史料必带来源；出处缺失条目不入库；不用内部 / 涉密数据；
 * 反事实推演仅四渡赤水一例，结论强制带「推演非史实、仅战术探讨」标注。
 */

/** 百年双线：上行 CPC 事件，下行国际共运事件。 */
enum class EventLine { CPC, INTERNATIONAL }

/** 党史事件条目；半屏 Sheet 显示背景 + 来源标注。 */
data class PartyEvent(
    val id: String?,
    val year: Int,
    val month: Int?,
    val day: Int?,
    val title: String,
    val place: String?,
    val lat: Double?,
    val lng: Double?,
    val summary: String,
    val source: String,
    val confidence: String?,
    val line: EventLine,
) {
    companion object {
        fun fromMap(raw: Map<String, Any?>): PartyEvent? {
            val year = PartyMaps.int(raw, "year") ?: return null
            val title = PartyMaps.str(raw, "title") ?: return null
            val summary = PartyMaps.str(raw, "summary") ?: return null
            val source = PartyMaps.str(raw, "source") ?: return null
            val line = when (PartyMaps.str(raw, "line")?.lowercase()) {
                "international", "intl" -> EventLine.INTERNATIONAL
                else -> EventLine.CPC
            }
            return PartyEvent(
                id = PartyMaps.str(raw, "id"),
                year = year,
                month = PartyMaps.int(raw, "month"),
                day = PartyMaps.int(raw, "day"),
                title = title,
                place = PartyMaps.str(raw, "place"),
                lat = PartyMaps.dbl(raw, "lat"),
                lng = PartyMaps.dbl(raw, "lng"),
                summary = summary,
                source = source,
                confidence = PartyMaps.str(raw, "confidence"),
                line = line,
            )
        }
    }
}

/** 经纬度点：[lng] 经度在前，对齐 GeoJSON 坐标序 [lng, lat]。 */
data class LngLat(val lng: Double, val lat: Double)

/** 根据地逐年示意多边形；贴地形渲染归 D17。 */
data class BaseArea(
    val id: String,
    val name: String,
    val year: Int,
    val ring: List<LngLat>,
    val tier: Int?,
    val note: String?,
    val source: String,
    val confidence: String?,
) {
    companion object {
        fun fromMap(raw: Map<String, Any?>): BaseArea? {
            val id = PartyMaps.str(raw, "id") ?: return null
            val name = PartyMaps.str(raw, "name") ?: return null
            val year = PartyMaps.int(raw, "year") ?: return null
            val source = PartyMaps.str(raw, "source") ?: return null

            val geometry = raw["geometry"] as? Map<String, Any?>
            val polygon = PartyMaps.list(geometry ?: emptyMap(), "coordinates")
            val ringRaw = polygon.firstOrNull() as? List<Any?> ?: emptyList()
            val ring = ringRaw.mapNotNull { point ->
                val pair = point as? List<Any?> ?: return@mapNotNull null
                val lng = (pair.getOrNull(0) as? Number)?.toDouble() ?: return@mapNotNull null
                val lat = (pair.getOrNull(1) as? Number)?.toDouble() ?: return@mapNotNull null
                if (PartyGeo.isValidCoord(lat, lng)) LngLat(lng, lat) else null
            }

            return BaseArea(
                id = id,
                name = name,
                year = year,
                ring = ring,
                tier = PartyMaps.int(raw, "tier"),
                note = PartyMaps.str(raw, "note"),
                source = source,
                confidence = PartyMaps.str(raw, "confidence"),
            )
        }
    }
}

/** 长征一段；里程 / 天数 / 海拔 / 原始电文本轮 F-73 缺项，留空标「待核」，不假填。 */
data class MarchSegment(
    val segIndex: Int,
    val name: String,
    val fromPlace: String,
    val toPlace: String?,
    val fromLat: Double?,
    val fromLng: Double?,
    val toLat: Double?,
    val toLng: Double?,
    val via: List<LngLat>,
    val year: Int?,
    val mileage: String?,
    val days: String?,
    val altitude: String?,
    val telegram: String?,
    val source: String,
    val confidence: String?,
) {
    companion object {
        fun fromMap(raw: Map<String, Any?>): MarchSegment? {
            val segIndex = PartyMaps.int(raw, "segIndex") ?: return null
            val name = PartyMaps.str(raw, "name") ?: return null
            val fromPlace = PartyMaps.str(raw, "fromPlace") ?: return null
            val source = PartyMaps.str(raw, "source") ?: return null
            val via = PartyMaps.list(raw, "viaPoints").mapNotNull { point ->
                val pair = point as? List<Any?> ?: return@mapNotNull null
                val lng = (pair.getOrNull(0) as? Number)?.toDouble() ?: return@mapNotNull null
                val lat = (pair.getOrNull(1) as? Number)?.toDouble() ?: return@mapNotNull null
                if (PartyGeo.isValidCoord(lat, lng)) LngLat(lng, lat) else null
            }
            return MarchSegment(
                segIndex = segIndex,
                name = name,
                fromPlace = fromPlace,
                toPlace = PartyMaps.str(raw, "toPlace"),
                fromLat = PartyMaps.dbl(raw, "fromLat"),
                fromLng = PartyMaps.dbl(raw, "fromLng"),
                toLat = PartyMaps.dbl(raw, "toLat"),
                toLng = PartyMaps.dbl(raw, "toLng"),
                via = via,
                year = PartyMaps.int(raw, "year"),
                mileage = PartyMaps.str(raw, "mileage"),
                days = PartyMaps.str(raw, "days"),
                altitude = PartyMaps.str(raw, "altitude"),
                telegram = PartyMaps.str(raw, "telegram"),
                source = source,
                confidence = PartyMaps.str(raw, "confidence"),
            )
        }
    }
}

/** 关键会议比较卡片；可选字段缺失回落「待核」，不用占位假数凑齐。 */
data class Conference(
    val name: String,
    val place: String?,
    val year: Int?,
    val attendees: String?,
    val resolution: String?,
    val significance: String?,
    val source: String?,
) {
    companion object {
        fun fromMap(raw: Map<String, Any?>): Conference? {
            val name = PartyMaps.str(raw, "name") ?: return null
            val source = PartyMaps.str(raw, "source") ?: return null
            return Conference(
                name = name,
                place = PartyMaps.str(raw, "place"),
                year = PartyMaps.int(raw, "year"),
                attendees = PartyMaps.str(raw, "attendees"),
                resolution = PartyMaps.str(raw, "resolution"),
                significance = PartyMaps.str(raw, "significance"),
                source = source,
            )
        }
    }
}

/** 人物关系网节点输入：核心圈 + L1 手校名单；CBDB 仅补充源（覆盖度待核）。 */
data class PartyRelationPerson(
    val id: String,
    val name: String,
    val core: Boolean,
    val note: String?,
)

/** 人物关系边：关系类型 + 出处；source/target 为节点 id。 */
data class PartyRelationEdge(
    val source: String,
    val target: String,
    val relation: String,
    val sourceRef: String?,
)
