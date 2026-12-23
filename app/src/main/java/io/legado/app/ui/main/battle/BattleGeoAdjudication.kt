package io.legado.app.ui.main.battle

import io.legado.app.ui.main.BattleGeoBridge
import io.legado.app.ui.main.ReplayDeck

/**
 * 地理裁决 · 全程回合聚合（app 侧纯 JVM，不引 android.*）。
 *
 * 〔裁决口径〕不采末回合快照：逐回合读取 deck.cards[].geoLines（内核四路裁决——
 * 天候路况查表 WeatherRoadwaySpeedResolver、行军路线 MarchRouteAdvisor、补给线
 * SupplyLineAdvisor、地形遮蔽 TerrainOcclusionModel）与 cards[].sideLines（兵力 / 补给 /
 * 士气差分），按回合顺序全程聚合：行军里程累计、宿营 / 受阻回合计数、补给末档与断粮回合、
 * 地形遮蔽取全程最大高差、路况取末回合系数并记受阻次数。数据依据另附 deck.events 逐回合
 * 战果事件与名册地形 / 天候 / 坐标登记。本层不造结论、不随机；内核阻断 / 缺字段落 Unknown
 * 视图，不解释为「顺利行军」或「粮道通畅」。
 */
object BattleGeoAdjudication {

    /** 单阵营全程裁决行。 */
    data class SideAdjudication(
        val sideId: String,
        val sideName: String,
        val routeText: String,
        val traveledKm: Double,
        val marchedTurns: Int,
        val encampedTurns: Int,
        val blockedTurns: Int,
        val supplyText: String,
        val supplyFinal: Double,
        val starvingTurns: Int,
        val occluded: Boolean,
        val maxHeightDiffM: Double?,
        val roadwayText: String,
        val lastCoefficient: Double?,
        val basis: String,
    )

    /** 全程裁决汇总。 */
    data class AdjudicationSummary(
        val totalTurns: Int,
        val sides: List<SideAdjudication>,
        val basisNote: String,
        val missing: List<String>,
    )

    /**
     * 按全部回合聚合裁决。
     * @param deck 逐回合回放装配结果；cards 为空时全程裁决落缺数据兜底，不补默认通畅结论。
     */
    fun adjudicate(deck: ReplayDeck): AdjudicationSummary {
        val cards = deck.cards
        val sideIds = cards.flatMap { it.sideLines }.map { it.sideId }.distinct()

        val sides = sideIds.map { sideId ->
            val name = cards.firstNotNullOfOrNull { c ->
                c.sideLines.firstOrNull { l -> l.sideId == sideId }?.sideName
            } ?: sideId

            var traveledKm = 0.0
            var marched = 0
            var encamped = 0
            var blocked = 0
            var starving = 0
            var occluded = false
            var maxDiff: Double? = null
            var lastCoefficient: Double? = null
            var supplyFinal = 0.0

            cards.forEach { card ->
                val line = card.sideLines.firstOrNull { it.sideId == sideId }
                val geo = card.geoLines.firstOrNull { it.sideId == sideId }
                if (line != null) supplyFinal = line.supplyAfter
                if (geo == null) return@forEach

                when (geo.route) {
                    is BattleGeoBridge.RouteVerdict.Marched -> {
                        marched++
                        traveledKm += geo.route.traveledKm ?: 0.0
                    }
                    is BattleGeoBridge.RouteVerdict.Encamped -> encamped++
                    is BattleGeoBridge.RouteVerdict.Blocked -> blocked++
                    is BattleGeoBridge.RouteVerdict.Unknown -> blocked++
                }
                when (geo.supply) {
                    is BattleGeoBridge.SupplyVerdict.Starving -> starving++
                    else -> Unit
                }
                when (geo.terrain) {
                    is BattleGeoBridge.TerrainVerdict.Occluded -> {
                        occluded = true
                        val d = geo.terrain.heightDiffM
                        if (maxDiff == null || d > maxDiff) maxDiff = d
                    }
                    else -> Unit
                }
                when (geo.roadway) {
                    is BattleGeoBridge.RoadwayVerdict.Passable -> lastCoefficient = geo.roadway.coefficient
                    else -> Unit
                }
            }

            val lastGeo = cards.lastOrNull()?.geoLines?.firstOrNull { it.sideId == sideId }
            val routeText = if (cards.isEmpty()) {
                "行军　不足：无回合记录"
            } else {
                "行军　全程推进 ${fmt1(traveledKm)} km · 接战 $marched · 宿营 $encamped · 受阻 $blocked"
            }
            val supplyText = lastGeo?.let { supplyLine(it.supply) } ?: "补给　不足：无回合记录"
            val roadwayText = lastGeo?.let { roadwayLine(it.roadway) } ?: "路况　不足：无回合记录"

            SideAdjudication(
                sideId = sideId,
                sideName = name,
                routeText = routeText,
                traveledKm = traveledKm,
                marchedTurns = marched,
                encampedTurns = encamped,
                blockedTurns = blocked,
                supplyText = supplyText,
                supplyFinal = supplyFinal,
                starvingTurns = starving,
                occluded = occluded,
                maxHeightDiffM = maxDiff,
                roadwayText = roadwayText,
                lastCoefficient = lastCoefficient,
                basis = "依据：${cards.size} 回合内核四路裁决 + 兵力补给士气差分；名册地形 / 天候 / 坐标登记",
            )
        }

        val missing = buildList {
            addAll(deck.warnings)
            if (cards.isEmpty()) add("回合帧表为空，全程裁决按缺数据兜底")
        }

        return AdjudicationSummary(
            totalTurns = cards.size,
            sides = sides,
            basisNote = "数据依据：逐回合 cards[].geoLines 内核四路裁决、cards[].sideLines 兵力补给士气差分、" +
                "deck.events 战果事件；名册 def 提供地形块 / 天候 / 坐标。",
            missing = missing,
        )
    }

    private fun fmt1(v: Double): String = "%.1f".format(v)
}
