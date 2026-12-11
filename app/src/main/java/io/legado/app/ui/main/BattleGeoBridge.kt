package io.legado.app.ui.main

import io.legado.app.core.campaign.MarchRouteAdvisor
import io.legado.app.core.campaign.MarchRouteContract
import io.legado.app.core.campaign.MarchScheduleContract
import io.legado.app.core.campaign.SupplyLineAdvisor
import io.legado.app.core.campaign.SupplyLineContract
import io.legado.app.core.campaign.TerrainOcclusionModel
import io.legado.app.core.campaign.WeatherRoadwaySpeedContract
import io.legado.app.core.campaign.WeatherRoadwaySpeedContract.SpeedOutcome
import io.legado.app.core.campaign.WeatherRoadwaySpeedResolver
import io.legado.app.core.port.GeoPoint
import io.legado.app.ui.map.crossing.model.ArmyDef
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.EventAction
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 战役沙盘 · 地理裁决 / 城池易手 / 目标达成判定桥接层（app 侧纯 JVM，不引 android.*）。
 *
 * 职责：把战役名册 [CampaignDefinition] 与逐回合运行态喂给 core/campaign 公开内核——
 * 天候路况查表 [WeatherRoadwaySpeedResolver]、行军路线裁决 [MarchRouteAdvisor]、
 * 补给线裁决 [SupplyLineAdvisor]、地形遮蔽模型 [TerrainOcclusionModel]——收成只读视图；
 * 城池易手按名册触发器事件登记，目标达成按胜利条件递归求值。本层不造战果、不随机、不读时钟；
 * 内核任一闸门阻断都落成对应「数据不足」视图，不外抛异常。
 *
 * 为什么独立成件：Activity 只做装配与渲染，裁决口径集中在此，便于后续单测逐例对账；
 * core 内部实现零改动，本层只消费其公开入口。
 */
object BattleGeoBridge {

    /** 基础日行上限（公里 / 日，未乘天候路况系数）；对齐日程契约基准日行程档，缺坐标时的兜底口径。 */
    private const val BASE_DAILY_KM: Double = 20.0

    /** 目标点抵达判定半径（公里）；与抵达条件常用一格多容差口径一致。 */
    private const val REACH_RADIUS_KM: Double = 3.0

    /** 记为城池易手的事件动作：夺城 / 城破失守；围困 / 歼灭只记攻势，不记归属。 */
    private val HANDOVER_ACTIONS: Set<EventAction> = setOf(
        EventAction.CAPTURE,
        EventAction.DEFEND_FALL,
    )

    /** 本回合某阵营运行态（由逐回合桥接层折入，只读不改内核名册）。 */
    data class SideRuntime(
        val sideId: String,
        val sideName: String,
        val strengthAfter: Double,
        val morale: Morale,
        val supplyAfter: Double,
        val armies: List<ArmyDef>,
    )

    // ── 地理裁决只读视图 ──────────────────────────────────────────────────────

    /** 天候 / 路况查表结论三态；与 core [SpeedOutcome] 逐态对应。 */
    sealed interface RoadwayVerdict {
        /** 可通行：系数为天候因子 × 路况因子。 */
        data class Passable(
            val coefficient: Double,
            val weatherLabel: String,
            val roadwayLabel: String,
        ) : RoadwayVerdict

        /** 不可通行：该天候 + 路况组合被内核规则表封死。 */
        data class Impassable(val reason: String) : RoadwayVerdict

        /** 数据不足：缺天候 / 路况标签，内核不落「速度正常」兜底。 */
        data class Unknown(val reason: String) : RoadwayVerdict
    }

    /** 行军路线裁决结论四态；与 core [MarchRouteContract.MarchOutcome] 逐态对应。 */
    sealed interface RouteVerdict {
        /** 本回合走完全程（或走到日行上限内最后一段）。 */
        data class Marched(
            val arrivalLabel: String?,
            val remainingDays: Double,
            val traveledKm: Double?,
            val reason: String,
        ) : RouteVerdict

        /** 日行上限耗尽，就地宿营。 */
        data class Encamped(val campLabel: String, val reason: String) : RouteVerdict

        /** 阻断：断粮 / 路况不可通 / 无宿营点。 */
        data class Blocked(val reason: String) : RouteVerdict

        /** 数据不足：快照缺字段 / 越界 / 速度未定。 */
        data class Unknown(val reason: String) : RouteVerdict
    }

    /** 补给线裁决结论五态；与 core [SupplyLineContract.SupplyOutcome] 逐态对应。 */
    sealed interface SupplyVerdict {
        data class Sufficient(
            val remainingDays: Double?,
            val dailySurplus: Double,
            val reason: String,
        ) : SupplyVerdict

        data class Tight(
            val remainingDays: Double,
            val dailyDeficit: Double,
            val reason: String,
        ) : SupplyVerdict

        data class Starving(val reason: String) : SupplyVerdict
        data class Cut(val reason: String) : SupplyVerdict
        data class Unknown(val reason: String) : SupplyVerdict
    }

    /** 地形遮蔽裁决结论三态；与 core 遮蔽模型 [OcclusionVerdict] 逐态对应。 */
    sealed interface TerrainVerdict {
        data object Clear : TerrainVerdict
        data class Occluded(val typeLabel: String, val heightDiffM: Double, val reason: String) : TerrainVerdict
        data class Unknown(val reason: String) : TerrainVerdict
    }

    /** 单阵营一回合地理裁决汇总：路况 / 航路 / 补给 / 地形四路结论。 */
    data class GeoLineVerdict(
        val sideId: String,
        val sideName: String,
        val roadway: RoadwayVerdict,
        val route: RouteVerdict,
        val supply: SupplyVerdict,
        val terrain: TerrainVerdict,
    )

    /** 城池易手记录（归属侧名已解析；null 表示无主 / 撤离后空城）。 */
    data class CityChangeView(
        val cityId: String,
        val cityName: String,
        val fromSideId: String?,
        val fromName: String?,
        val toSideId: String?,
        val toName: String?,
        val turn: Int,
    )

    /**
     * 单条目标条件求值结果；[held] 为 null = 待定 / 数据不足，不补默认未达成。
     * [children] 仅 COMPOUND 条件非空，按 AND / OR 递归求值。
     */
    data class ObjectiveVerdict(
        val type: VictoryType,
        val target: String?,
        val side: String?,
        val held: Boolean?,
        val basis: String,
        val children: List<ObjectiveVerdict>,
    )

    // ── 地理裁决装配 ─────────────────────────────────────────────────────────

    /** 逐阵营装配本回合四路裁决；任一内核闸门阻断落对应 Unknown / 阻断视图。 */
    fun assess(def: CampaignDefinition, runtime: List<SideRuntime>, turn: Int): List<GeoLineVerdict> {
        val weather = WeatherRoadwaySpeedResolver.parseWeather(def.weather?.condition)
        val roadwayKind = classifyRoadway(def)
        val roadwayOutcome = WeatherRoadwaySpeedResolver.resolve(weather, roadwayKind)
        val routeLength = routeLengthKm(def)
        val cutOff = def.events.any {
            it.trigger.turn == turn && it.action == EventAction.SUPPLY_CUT
        }

        return runtime.map { side ->
            val routeOutcome = decideRoute(def, side, roadwayOutcome, routeLength)
            val supplyOutcome = evaluateSupply(side, roadwayOutcome, routeLength, cutOff)
            val terrainOutcome = judgeTerrain(def, side)
            GeoLineVerdict(
                sideId = side.sideId,
                sideName = side.sideName,
                roadway = roadwayOf(roadwayOutcome),
                route = routeOf(routeOutcome),
                supply = supplyOf(supplyOutcome),
                terrain = terrainOf(terrainOutcome),
            )
        }
    }

    /** 路况分类：有河川归渡口涉渡，有山脊归山径，余皆官道；纯按名册地形块判定。 */
    private fun classifyRoadway(def: CampaignDefinition): WeatherRoadwaySpeedContract.RoadwayKind = when {
        def.terrain.rivers.isNotEmpty() -> WeatherRoadwaySpeedContract.RoadwayKind.FORD
        def.terrain.ridges.isNotEmpty() -> WeatherRoadwaySpeedContract.RoadwayKind.MOUNTAIN_PATH
        else -> WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY
    }

    /** 路线里程（公里）：首军位置 → 目标点 / 战役聚焦中心；坐标缺件返回 null，交裁决落数据不足。 */
    private fun routeLengthKm(def: CampaignDefinition): Double? {
        val army = def.armies.firstOrNull() ?: return null
        val dest = army.target ?: def.focus.center
        if (isOriginPlaceholder(army.pos.lat, army.pos.lng) && army.target == null) return null
        return haversineKm(army.pos.lat, army.pos.lng, dest.lat, dest.lng)
    }

    /** 行军路线裁决：组路线请求快照交内核 [MarchRouteAdvisor.decide]。 */
    private fun decideRoute(
        def: CampaignDefinition,
        side: SideRuntime,
        roadwayOutcome: SpeedOutcome,
        routeLength: Double?,
    ): MarchRouteContract.MarchOutcome {
        val army = side.armies.firstOrNull() ?: return MarchRouteContract.MarchOutcome.InsufficientData("军队标识为空，路线记录无法归属")
        if (routeLength == null) {
            return MarchRouteContract.MarchOutcome.InsufficientData("缺行军坐标，路线里程无法测算")
        }
        val speedBase = side.armies.maxOfOrNull { it.type.speedBase } ?: 1.0
        val request = MarchRouteContract.MarchRequest(
            armyId = army.id,
            baseDailyKm = BASE_DAILY_KM * speedBase.coerceAtLeast(1.0),
            provisionsDays = side.supplyAfter.coerceAtLeast(0.0),
            segments = listOf(
                MarchRouteContract.RouteSegment(
                    segmentId = "route-${side.sideId}",
                    segmentName = "进军路线",
                    lengthKm = routeLength,
                    outcome = roadwayOutcome,
                ),
            ),
            camps = emptyList(),
        )
        return MarchRouteAdvisor.decide(request)
    }

    /** 补给线裁决：组补给快照交内核 [SupplyLineAdvisor.evaluate]。 */
    private fun evaluateSupply(
        side: SideRuntime,
        roadwayOutcome: SpeedOutcome,
        routeLength: Double?,
        cutOff: Boolean,
    ): SupplyLineContract.SupplyOutcome {
        val army = side.armies.firstOrNull() ?: return SupplyLineContract.SupplyOutcome.InsufficientData("军队标识为空，补给记录无法归属")
        val terrainFactor = when (roadwayOutcome) {
            is SpeedOutcome.Passable -> roadwayOutcome.coefficient.coerceIn(
                SupplyLineContract.Contract.TERRAIN_FACTOR_MIN,
                SupplyLineContract.Contract.TERRAIN_FACTOR_MAX,
            )
            else -> 1.0
        }
        val snapshot = SupplyLineContract.SupplySnapshot(
            armyId = army.id,
            armyName = side.sideName,
            routeLength = routeLength,
            dailyCapacity = side.strengthAfter.coerceAtLeast(0.0),
            currentStock = side.supplyAfter.coerceAtLeast(0.0),
            dailyConsumption = side.strengthAfter * MarchScheduleContract.Contract.RATION_PER_SOLDIER_DAY,
            terrainFactor = terrainFactor,
            cutOff = cutOff,
        )
        return SupplyLineAdvisor.evaluate(snapshot)
    }

    /** 地形遮蔽裁决：观察点取首军位置，目标点取胜利条件点 / 聚焦中心；高程缺件由内核落数据不足。 */
    private fun judgeTerrain(def: CampaignDefinition, side: SideRuntime): io.legado.app.core.campaign.OcclusionVerdict {
        val army = side.armies.firstOrNull() ?: return io.legado.app.core.campaign.OcclusionVerdict.InsufficientData("缺观察点军队，无法做地形比对")
        val dest = def.victory.point ?: def.focus.center
        val observer = GeoPoint(army.pos.lat, army.pos.lng, null)
        val target = GeoPoint(dest.lat, dest.lng, null)
        val ridge = def.terrain.ridges.firstOrNull()
        val snapshot = io.legado.app.core.campaign.OcclusionSnapshot(
            observer = observer,
            target = target,
            terrainKind = if (ridge != null) {
                io.legado.app.core.campaign.TerrainKind.MOUNTAIN
            } else {
                io.legado.app.core.campaign.TerrainKind.OPEN
            },
            ridge = ridge?.let {
                io.legado.app.core.campaign.RidgeOccluder(
                    crestElevationM = null,
                    crestFraction = 0.5,
                )
            },
        )
        return TerrainOcclusionModel.synthesize(snapshot)
    }

    // ── 城池易手登记 ─────────────────────────────────────────────────────────

    /** 按名册触发器事件登记本回合城池易手；无夺城 / 城破事件返空表，不造归属。 */
    fun cityChangesFor(def: CampaignDefinition, turn: Int): List<CityChangeView> {
        val events = def.events.filter {
            it.trigger.turn == turn && it.action in HANDOVER_ACTIONS
        }
        if (events.isEmpty()) return emptyList()
        val winner = def.victory.side
        val loser = def.sides.firstOrNull { it.id != winner }
        return events.map { event ->
            val cityId = event.target ?: event.value ?: event.reason.ifBlank { "城-${turn}" }
            CityChangeView(
                cityId = cityId,
                cityName = event.reason.ifBlank { cityId },
                fromSideId = loser?.id,
                fromName = loser?.name,
                toSideId = winner,
                toName = def.sides.firstOrNull { it.id == winner }?.name,
                turn = turn,
            )
        }
    }

    // ── 目标条件求值 ─────────────────────────────────────────────────────────

    /** 递归求值胜利条件；COMPOUND 按 op 组合子条件；缺坐标 / 缺目标落 held = null。 */
    fun assessObjective(def: CampaignDefinition, runtime: List<SideRuntime>): ObjectiveVerdict =
        evaluateObjective(def.victory, runtime)

    private fun evaluateObjective(victory: VictoryDef, runtime: List<SideRuntime>): ObjectiveVerdict {
        return when (victory.type) {
            VictoryType.COMPOUND -> {
                val children = victory.sub.map { evaluateObjective(it, runtime) }
                val held = if (victory.op.equals("OR", ignoreCase = true)) {
                    children.any { it.held == true }
                } else {
                    children.all { it.held == true }
                }
                ObjectiveVerdict(
                    type = VictoryType.COMPOUND,
                    target = victory.target,
                    side = victory.side,
                    held = held,
                    basis = "组合条件（${victory.op.uppercase()}）：${children.size} 条子条件",
                    children = children,
                )
            }

            VictoryType.ANNIHILATE -> {
                val target = runtime.firstOrNull { it.sideId == victory.target }
                    ?: runtime.firstOrNull { rt -> rt.armies.any { it.id == victory.target } }
                if (target == null) {
                    ObjectiveVerdict(victory.type, victory.target, victory.side, null, "目标方「${victory.target ?: "未登记"}」未在名册阵营中", emptyList())
                } else {
                    ObjectiveVerdict(
                        victory.type, victory.target, victory.side,
                        held = target.strengthAfter <= 0.0,
                        basis = "目标方可战兵力 ${fmt(target.strengthAfter)}，${if (target.strengthAfter <= 0.0) "已归零" else "尚存可战之兵"}",
                        children = emptyList(),
                    )
                }
            }

            VictoryType.ROUT -> {
                val enemies = runtime.filter { it.sideId != victory.side }
                val held = enemies.isNotEmpty() && enemies.all { it.morale == Morale.BROKEN }
                ObjectiveVerdict(
                    victory.type, victory.target, victory.side, held,
                    basis = "敌军 ${enemies.size} 部，${if (held) "士气均已溃散" else "尚有未溃散部"}",
                    children = emptyList(),
                )
            }

            VictoryType.DEFEND -> {
                val defender = runtime.firstOrNull { it.sideId == victory.side }
                if (defender == null) {
                    ObjectiveVerdict(victory.type, victory.target, victory.side, null, "守备方「${victory.side ?: "未登记"}」未在名册阵营中", emptyList())
                } else {
                    val holding = defender.strengthAfter > 0.0 && defender.morale != Morale.BROKEN
                    ObjectiveVerdict(
                        victory.type, victory.target, victory.side, holding,
                        basis = "守备方可战兵力 ${fmt(defender.strengthAfter)}、士气 ${defender.morale.label()}",
                        children = emptyList(),
                    )
                }
            }

            VictoryType.CAPTURE -> {
                ObjectiveVerdict(
                    victory.type, victory.target, victory.side, null,
                    basis = "据点连续占领回合数未登记，按名册夺城事件回注归属",
                    children = emptyList(),
                )
            }

            VictoryType.ESCAPE, VictoryType.REACH_POINT -> {
                val point = victory.point
                if (point == null) {
                    ObjectiveVerdict(victory.type, victory.target, victory.side, null, "缺目标点坐标，抵达与否无法判定", emptyList())
                } else {
                    val army = runtime.firstOrNull { it.sideId == victory.side }?.armies
                        ?: emptyList()
                    val reached = army.any {
                        haversineKm(it.pos.lat, it.pos.lng, point.lat, point.lng) <= REACH_RADIUS_KM
                    }
                    ObjectiveVerdict(
                        victory.type, victory.target, victory.side, reached,
                        basis = "目标点半径 ${REACH_RADIUS_KM} 公里内${if (reached) "已见我方军队" else "未见我方军队"}",
                        children = emptyList(),
                    )
                }
            }
        }
    }

    // ── 内核结论 → 视图映射 ─────────────────────────────────────────────────

    private fun roadwayOf(outcome: SpeedOutcome): RoadwayVerdict = when (outcome) {
        is SpeedOutcome.Passable -> RoadwayVerdict.Passable(
            coefficient = outcome.coefficient,
            weatherLabel = weatherLabel(outcome.weather),
            roadwayLabel = roadwayLabel(outcome.roadway),
        )
        is SpeedOutcome.Impassable -> RoadwayVerdict.Impassable(outcome.reason)
        is SpeedOutcome.Undetermined -> RoadwayVerdict.Unknown(outcome.reason)
    }

    private fun routeOf(outcome: MarchRouteContract.MarchOutcome): RouteVerdict = when (outcome) {
        is MarchRouteContract.MarchOutcome.Marched -> RouteVerdict.Marched(
            arrivalLabel = outcome.arrival?.siteName,
            remainingDays = outcome.remainingDays,
            traveledKm = outcome.segments.sumOf { it.lengthKm },
            reason = outcome.reason,
        )
        is MarchRouteContract.MarchOutcome.Encamped -> RouteVerdict.Encamped(
            campLabel = outcome.atNode.siteName,
            reason = outcome.reason,
        )
        is MarchRouteContract.MarchOutcome.Blocked -> RouteVerdict.Blocked(outcome.reason)
        is MarchRouteContract.MarchOutcome.InsufficientData -> RouteVerdict.Unknown(outcome.reason)
    }

    private fun supplyOf(outcome: SupplyLineContract.SupplyOutcome): SupplyVerdict = when (outcome) {
        is SupplyLineContract.SupplyOutcome.Sufficient -> SupplyVerdict.Sufficient(
            remainingDays = outcome.remainingDays,
            dailySurplus = outcome.dailySurplus,
            reason = outcome.reason,
        )
        is SupplyLineContract.SupplyOutcome.Tight -> SupplyVerdict.Tight(
            remainingDays = outcome.remainingDays,
            dailyDeficit = outcome.dailyDeficit,
            reason = outcome.reason,
        )
        is SupplyLineContract.SupplyOutcome.Starving -> SupplyVerdict.Starving(outcome.reason)
        is SupplyLineContract.SupplyOutcome.Cut -> SupplyVerdict.Cut(outcome.reason)
        is SupplyLineContract.SupplyOutcome.InsufficientData -> SupplyVerdict.Unknown(outcome.reason)
    }

    private fun terrainOf(outcome: io.legado.app.core.campaign.OcclusionVerdict): TerrainVerdict = when (outcome) {
        io.legado.app.core.campaign.OcclusionVerdict.Clear -> TerrainVerdict.Clear
        is io.legado.app.core.campaign.OcclusionVerdict.Occluded -> TerrainVerdict.Occluded(
            typeLabel = outcome.type.name,
            heightDiffM = outcome.heightDiffM,
            reason = outcome.reason,
        )
        is io.legado.app.core.campaign.OcclusionVerdict.InsufficientData -> TerrainVerdict.Unknown(outcome.reason)
    }

    private fun weatherLabel(weather: WeatherRoadwaySpeedContract.WeatherKind): String = when (weather) {
        WeatherRoadwaySpeedContract.WeatherKind.SUNNY -> "晴"
        WeatherRoadwaySpeedContract.WeatherKind.RAIN -> "雨"
        WeatherRoadwaySpeedContract.WeatherKind.SNOW -> "雪"
        WeatherRoadwaySpeedContract.WeatherKind.FOG -> "雾"
        WeatherRoadwaySpeedContract.WeatherKind.DUST -> "沙尘"
    }

    private fun roadwayLabel(roadway: WeatherRoadwaySpeedContract.RoadwayKind): String = when (roadway) {
        WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY -> "官道"
        WeatherRoadwaySpeedContract.RoadwayKind.MOUNTAIN_PATH -> "山径"
        WeatherRoadwaySpeedContract.RoadwayKind.MUD -> "泥泞"
        WeatherRoadwaySpeedContract.RoadwayKind.FORD -> "渡口"
    }

    private fun Morale.label(): String = when (this) {
        Morale.HIGH -> "高昂"
        Morale.STEADY -> "平稳"
        Morale.WAVERING -> "动摇"
        Morale.BROKEN -> "溃散"
    }

    private fun isOriginPlaceholder(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && hypot(lat, lng) < 1e-6

    private fun haversineKm(latA: Double, lngA: Double, latB: Double, lngB: Double): Double {
        val r = 6371.0088
        val dLat = Math.toRadians(latB - latA)
        val dLng = Math.toRadians(lngB - lngA)
        val a = sin(dLat / 2).pow2() +
            cos(Math.toRadians(latA)) * cos(Math.toRadians(latB)) * sin(dLng / 2).pow2()
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a.coerceAtLeast(0.0)))
    }

    private fun Double.pow2(): Double = this * this

    private fun fmt(value: Double): String = "%.1f".format(value)
}
