package io.legado.app.ui.main.battle

import io.legado.app.ui.main.CampaignOverlayOutcome
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui.map.crossing.model.ArmyDef
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Morale

/**
 * 战役沙盘 · 回合态势快照装配（app 侧纯 JVM，不引 android.*）。
 *
 * 职责：把名册 [CampaignDefinition] 与回放 deck [ReplayDeck] 折成沙盘逐回合视图——
 * 阵营落点 / 行军线推进段 / 目标点 / 降级留痕。坐标只取名册 initialPos、target 与
 * routes.tsv 折线（经 [CampaignOverlayOutcome] 装入）；本层不造点位、不随机、不读时钟。
 *
 * 回合态势口径：第 t 回合（0 起）进度 p = (t+1)/duration；有折线阵营沿折线在途经点间
 * 按 p 线性插值，无折线阵营由 initialPos → target 按 p 插值；坐标缺记 / 非法 / 原点
 * 占位 (0,0) 落 null，本回合不落点，由渲染层出显式缺坐标标注，不留白点。
 */
object BattleSandboxModel {

    /** 回合上限收口：与回放桥接层同一 30 回合档，避免进度分母失控。 */
    private const val MAX_ROUNDS_CAP: Int = 30

    /** 沙盘一回合阵营落点。 */
    data class SandboxPlacement(
        val sideId: String,
        val sideName: String,
        val ordinal: Int,
        val lat: Double?,
        val lng: Double?,
        val strengthAfter: Double,
        val supplyAfter: Double,
        val morale: Morale,
        val dead: Boolean,
        val label: String,
    ) {
        /** 是否持有可上屏坐标；false = 名册缺坐标，本回合不落点。 */
        val hasCoordinate: Boolean get() = lat != null && lng != null
    }

    /** 一回合行军线：已推进到 [reachedIndex] 段，折线点列按名册 / tsv 真实坐标。 */
    data class SandboxRoute(
        val routeId: String,
        val sideId: String,
        val sideOrdinal: Int,
        val retreat: Boolean,
        val waypoints: List<Geo>,
        val reachedIndex: Int,
    )

    /** 一回合沙盘态势。 */
    data class SandboxTurn(
        val turn: Int,
        val placements: List<SandboxPlacement>,
        val routes: List<SandboxRoute>,
    )

    /** 沙盘装配结果（不可变快照）。 */
    data class SandboxModel(
        val turns: List<SandboxTurn>,
        val title: String,
        val focusLat: Double,
        val focusLng: Double,
        val focusRadiusKm: Double,
        val objectiveLat: Double?,
        val objectiveLng: Double?,
        val degraded: List<String>,
    )

    /**
     * 装配逐回合沙盘态势。
     * @param def 名册静态定义（坐标 / 地形 / 天候 / 阵营 / 军队）
     * @param deck 逐回合回放装配结果（兵力 / 补给 / 士气差分 + 四路裁决）
     * @param overlay 战役标注 / 折线装配结果（routes.tsv 真实途经点）
     */
    fun assemble(
        def: CampaignDefinition,
        deck: ReplayDeck,
        overlay: CampaignOverlayOutcome?,
    ): SandboxModel {
        val duration = def.duration.coerceIn(1, MAX_ROUNDS_CAP)
        val sideOrder = def.sides.mapIndexed { index, side -> side.id to index }.toMap()
        val routes = (overlay as? CampaignOverlayOutcome.Ready)?.routes.orEmpty()

        val objectivePoint = def.victory.point
            ?: def.armies.firstOrNull {
                it.id == def.victory.target || it.sideId == def.victory.target
            }?.pos?.takeIf { isPlausible(it) }

        val turns = deck.cards.map { card ->
            val lines = card.sideLines.associateBy { it.sideId }
            val placements = def.sides.map { side ->
                val line = lines[side.id]
                val armies = def.armies.filter { it.sideId == side.id }
                val route = routes.firstOrNull { it.sideId == side.id }
                val point = resolvePoint(armies, route?.waypoints?.map { Geo(lat = it.lat, lng = it.lng) }, card.turn, duration)
                val strength = line?.strengthAfter ?: armies.sumOf { it.strength }
                val supply = line?.supplyAfter ?: armies.sumOf { it.supply.toDouble() }
                val morale = line?.moraleAfter
                    ?: armies.minByOrNull { it.morale.ordinal }?.morale
                    ?: Morale.STEADY
                val dead = line != null && (line.strengthAfter <= 0.0 || line.moraleAfter == Morale.BROKEN)
                SandboxPlacement(
                    sideId = side.id,
                    sideName = side.name.ifBlank { side.id },
                    ordinal = sideOrder[side.id] ?: 0,
                    lat = point?.lat,
                    lng = point?.lng,
                    strengthAfter = strength,
                    supplyAfter = supply,
                    morale = morale,
                    dead = dead,
                    label = armies.firstOrNull()?.name ?: side.name.ifBlank { side.id },
                )
            }
            val routesView = routes.map { route ->
                val reached = if (route.waypoints.size <= 1) {
                    0
                } else {
                    ((card.turn + 1).toDouble() / duration * (route.waypoints.size - 1))
                        .toInt().coerceIn(0, route.waypoints.size - 1)
                }
                SandboxRoute(
                    routeId = route.routeId,
                    sideId = route.sideId,
                    sideOrdinal = sideOrder[route.sideId] ?: -1,
                    retreat = route.retreat,
                    waypoints = route.waypoints.map { Geo(lat = it.lat, lng = it.lng) },
                    reachedIndex = reached,
                )
            }
            SandboxTurn(turn = card.turn, placements = placements, routes = routesView)
        }

        val degraded = buildList {
            if (def.degraded) add("战役名册解析降级：字段残缺按默认值兜底")
            addAll(def.warnings)
            addAll(deck.warnings)
        }

        return SandboxModel(
            turns = turns,
            title = def.title.ifBlank { def.id },
            focusLat = def.focus.center.lat,
            focusLng = def.focus.center.lng,
            focusRadiusKm = def.focus.radiusKm,
            objectiveLat = objectivePoint?.lat,
            objectiveLng = objectivePoint?.lng,
            degraded = degraded,
        )
    }

    /** 阵营落点：折线优先，其次 initialPos → target 插值；缺记 / 非法 / 原点占位返 null。 */
    private fun resolvePoint(
        armies: List<ArmyDef>,
        waypoints: List<Geo>?,
        turn: Int,
        duration: Int,
    ): Geo? {
        val p = ((turn + 1).toDouble() / duration).coerceIn(0.0, 1.0)
        if (!waypoints.isNullOrEmpty()) {
            return routePoint(waypoints, p)?.takeIf { isPlausible(it) }
        }
        val army = armies.firstOrNull() ?: return null
        val start = army.pos.takeIf { isPlausible(it) } ?: return null
        val dest = army.target?.takeIf { isPlausible(it) }
        return if (dest == null) start else interp(start, dest, p)
    }

    /** 沿折线按进度插值；单点折线原地返回，空折线返 null。 */
    private fun routePoint(wps: List<Geo>, p: Double): Geo? {
        if (wps.isEmpty()) return null
        if (wps.size == 1) return wps.first()
        val f = p.coerceIn(0.0, 1.0) * (wps.size - 1)
        val i = f.toInt().coerceIn(0, wps.size - 2)
        return interp(wps[i], wps[i + 1], f - i)
    }

    private fun interp(a: Geo, b: Geo, t: Double): Geo {
        val k = t.coerceIn(0.0, 1.0)
        return Geo(lat = a.lat + (b.lat - a.lat) * k, lng = a.lng + (b.lng - a.lng) * k)
    }

    /** 坐标可信判定：有限且非 (0,0) 原点占位（解析缺记回落点，不是真实点位）。 */
    private fun isPlausible(geo: Geo): Boolean =
        geo.lat.isFinite() && geo.lng.isFinite() && !(geo.lat == 0.0 && geo.lng == 0.0)
}
