package io.legado.app.ui.main

import io.legado.app.core.campaign.BattleOutcomeSummaryAdvisor
import io.legado.app.core.campaign.BattleOutcomeSummaryContract
import io.legado.app.core.campaign.SupplyLineConnectivity
import io.legado.app.core.campaign.WeatherRoadwaySpeedContract
import io.legado.app.core.campaign.WeatherRoadwaySpeedResolver
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.EventAction

/**
 * 战役盘面 · 史实对照 / 占领台账 / 粮道拓扑 / 水体断面桥接层（app 侧纯 JVM，不引 android.*）。
 *
 * 职责：把名册登记数据折成内核契约可受理的只读快照，交 core/campaign 公开入口裁决——
 * 战果与史实偏差 [BattleOutcomeSummaryAdvisor.summarize]、粮道路网连通
 * [SupplyLineConnectivity.Contract.evaluate]、涉渡口径 [WeatherRoadwaySpeedResolver.resolve]；
 * 占领台账按内核夺城规则（连续占领回合数 ≥ holdTurns）回注易手回合。本层不造战果、不随机、
 * 不读时钟；名册未登记的输入一律落显式「数据不足」视图，不补默认连通 / 吻合结论。
 *
 * 为什么独立成件：对照 / 台账 / 拓扑口径集中在此，便于单测逐例对账；core 内部实现零改动，
 * 本层只消费其公开入口。
 */
object BattleOutlookBridge {

    // ── 史实伤亡区间对照 ──────────────────────────────────────────────────────

    /**
     * 单阵营伤亡对照行。
     *
     * @param actualLoss 推演累计损耗（before − after 逐回合求和，内核汇总口径）
     * @param minLoss 史实区间下界；null = 名册未登记该阵营区间
     * @param maxLoss 史实区间上界；null = 名册未登记该阵营区间
     * @param verdict 区间内 / 偏高 / 偏低 / 无基准
     * @param level 偏差等级（吻合 / 轻微 / 中度 / 严重）；无基准为 null
     * @param basis 判定依据（区间值 / 倍率 / 缺失维度）
     */
    data class CasualtyRow(
        val sideId: String,
        val sideName: String,
        val actualLoss: Double,
        val minLoss: Double?,
        val maxLoss: Double?,
        val verdict: String,
        val level: String?,
        val basis: String,
    )

    /** 史实对照封闭结论；状态四态与内核 [BattleOutcomeSummaryContract.BattleOutcomeResult] 逐态对应。 */
    data class CasualtyVerdict(
        val state: String,
        val rows: List<CasualtyRow>,
        val missing: List<String>,
        val reason: String?,
        val deviations: List<String>,
    )

    /**
     * 推演伤亡 vs 史实区间比对。名册未登记伤亡区间 / 胜败方 / 城池归属 / 目标口径时，
     * 基准传 null，内核落部分汇总；面板逐行标注「无基准」，不编造区间。
     */
    fun compareCasualties(
        events: List<BattleOutcomeSummaryContract.TurnEvent>,
        def: CampaignDefinition,
    ): CasualtyVerdict {
        // 名册 JSON 当前未登记任何史实基准维度（伤亡区间 / 胜方 / 败方 / 城池归属 / 目标达成）；
        // 基准传 null，交内核 Partial 口径留痕，不在上层猜区间、猜胜败。
        val baseline: BattleOutcomeSummaryContract.HistoricalBaseline? = null
        val result = BattleOutcomeSummaryAdvisor.summarize(events, baseline)

        return when (result) {
            is BattleOutcomeSummaryContract.BattleOutcomeResult.Summarized -> {
                val rows = result.summary.sideLosses.map { (sideId, loss) ->
                    CasualtyRow(
                        sideId = sideId,
                        sideName = result.summary.sideNames[sideId] ?: sideId,
                        actualLoss = loss,
                        minLoss = null,
                        maxLoss = null,
                        verdict = "无基准",
                        level = null,
                        basis = "名册未登记史实伤亡区间，累计损耗 ${"%.1f".format(loss)} 无从比对",
                    )
                }
                CasualtyVerdict(
                    state = "吻合",
                    rows = rows,
                    missing = emptyList(),
                    reason = null,
                    deviations = result.deviations.map { describeDeviation(it) },
                )
            }

            is BattleOutcomeSummaryContract.BattleOutcomeResult.Partial -> {
                val rows = result.summary.sideLosses.map { (sideId, loss) ->
                    CasualtyRow(
                        sideId = sideId,
                        sideName = result.summary.sideNames[sideId] ?: sideId,
                        actualLoss = loss,
                        minLoss = null,
                        maxLoss = null,
                        verdict = "无基准",
                        level = null,
                        basis = "名册未登记史实伤亡区间，累计损耗 ${"%.1f".format(loss)} 无从比对",
                    )
                }
                CasualtyVerdict(
                    state = "部分汇总",
                    rows = rows,
                    missing = result.missing,
                    reason = result.reason,
                    deviations = emptyList(),
                )
            }

            is BattleOutcomeSummaryContract.BattleOutcomeResult.Contradicted -> CasualtyVerdict(
                state = "硬冲突",
                rows = emptyList(),
                missing = emptyList(),
                reason = result.reasons.joinToString("；"),
                deviations = emptyList(),
            )

            is BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData -> CasualtyVerdict(
                state = "数据不足",
                rows = emptyList(),
                missing = emptyList(),
                reason = result.reason,
                deviations = emptyList(),
            )
        }
    }

    /** 偏差条目中文描述：类别 + 等级 + 内核原文依据。 */
    private fun describeDeviation(d: BattleOutcomeSummaryContract.Deviation): String {
        val category = when (d.category) {
            BattleOutcomeSummaryContract.DeviationCategory.CASUALTY_OVER -> "伤亡偏高"
            BattleOutcomeSummaryContract.DeviationCategory.CASUALTY_UNDER -> "伤亡偏低"
            BattleOutcomeSummaryContract.DeviationCategory.CITY_HOLDING -> "城池归属"
            BattleOutcomeSummaryContract.DeviationCategory.CITY_REPEAT_TRADE -> "反复易手"
            BattleOutcomeSummaryContract.DeviationCategory.OBJECTIVE_MISMATCH -> "目标不符"
        }
        val level = when (d.level) {
            BattleOutcomeSummaryContract.DeviationLevel.MATCH -> "吻合"
            BattleOutcomeSummaryContract.DeviationLevel.MINOR -> "轻微"
            BattleOutcomeSummaryContract.DeviationLevel.MODERATE -> "中度"
            BattleOutcomeSummaryContract.DeviationLevel.SEVERE -> "严重"
        }
        return "$category（$level）：${d.description}"
    }

    // ── 占领回合台账 ──────────────────────────────────────────────────────────

    /**
     * 单条占领 / 易手台账记录。
     *
     * @param turn 易手回合（名册夺城 / 城破事件回合）
     * @param heldTurns 到推演末回合的连续占领回合数；无归属数据为 null
     * @param threshold 内核夺城阈值（名册 victory.holdTurns）
     * @param thresholdMet 是否已达阈值；数据不足为 null
     * @param basis 依据：内核规则口径 + 阈值出处
     */
    data class CaptureEntry(
        val cityId: String,
        val cityName: String,
        val fromSideId: String?,
        val fromName: String?,
        val toSideId: String?,
        val toName: String?,
        val turn: Int,
        val heldTurns: Int?,
        val threshold: Int,
        val thresholdMet: Boolean?,
        val basis: String,
    )

    /**
     * 占领回合台账：按内核夺城规则回注易手回合。
     *
     * 规则口径（引擎胜利判定同口径）：据点连续占领回合数 ≥ `victory.holdTurns` 记夺城成立；
     * 本推演桥接未维护 `pointHolders / captureHoldTurns` 活表，占领回合由名册易手事件回推：
     * 自易手回合起算至末回合。名册无夺城 / 城破事件时落显式占位条目，标注内核无该数据，不悬空。
     */
    fun captureLedger(
        def: CampaignDefinition,
        changes: List<BattleGeoBridge.CityChangeView>,
        lastTurn: Int?,
    ): List<CaptureEntry> {
        val threshold = def.victory.holdTurns
        val ruleBasis = "内核夺城规则：连续占领回合数 ≥ holdTurns（=$threshold，取自名册 victory.holdTurns）"

        if (changes.isEmpty()) {
            return listOf(
                CaptureEntry(
                    cityId = "—",
                    cityName = "未登记据点",
                    fromSideId = null,
                    fromName = null,
                    toSideId = null,
                    toName = null,
                    turn = -1,
                    heldTurns = null,
                    threshold = threshold,
                    thresholdMet = null,
                    basis = "名册未登记夺城 / 城破事件，pointHolders 未维护，内核无据点占领回合数据；$ruleBasis 无从核对",
                ),
            )
        }

        return changes.map { change ->
            val heldTurns = lastTurn?.let { it - change.turn + 1 }
            val thresholdMet = heldTurns?.let { it >= threshold }
            CaptureEntry(
                cityId = change.cityId,
                cityName = change.cityName,
                fromSideId = change.fromSideId,
                fromName = change.fromName,
                toSideId = change.toSideId,
                toName = change.toName,
                turn = change.turn,
                heldTurns = heldTurns,
                threshold = threshold,
                thresholdMet = thresholdMet,
                basis = if (def.victory.type == io.legado.app.ui.map.crossing.model.VictoryType.CAPTURE) {
                    "$ruleBasis；第 ${change.turn} 回合易手，至末回合连续占领 ${heldTurns ?: "?"} 回合"
                } else {
                    "本战胜利条件非夺城，台账仅登记实际易手；$ruleBasis 不适用本战条件"
                },
            )
        }
    }

    // ── 粮道补给线拓扑连通性 ──────────────────────────────────────────────────

    /** 粮道拓扑封闭结论；状态四态与内核 [SupplyLineConnectivity.SupplyConnectivity] 逐态对应。 */
    data class TopologyVerdict(
        val state: String,
        val reason: String,
        val nodes: List<String>,
        val gaps: List<String>,
        val cuts: List<String>,
        val basis: String,
    )

    /**
     * 粮道路网连通 / 阻断判定。名册当前未登记粮仓 / 渡口 / 城池节点与道路 / 水路折线边，
     * 节点仅按在册军队折为前线节点，补给源表为空；交内核 [SupplyLineConnectivity.Contract.evaluate]
     * 裁决，源空 / 边缺落数据不足，不默认粮道通畅。
     */
    fun evaluateTopology(
        def: CampaignDefinition,
        runtime: List<BattleGeoBridge.SideRuntime>,
    ): TopologyVerdict {
        val nodes = runtime.map { side ->
            SupplyLineConnectivity.SupplyNode(
                id = side.sideId,
                kind = SupplyLineConnectivity.NodeKind.CITY,
                demand = side.strengthAfter.coerceAtLeast(0.0),
            )
        }
        // 名册无后方仓 / 渡口登记：补给源表为空，边表亦无道路 / 水路折线可折。
        val sources = emptyList<String>()
        val edges = emptyList<SupplyLineConnectivity.SupplyEdge>()
        val topology = SupplyLineConnectivity.SupplyTopology(
            nodes = nodes,
            edges = edges,
            sources = sources,
        )

        val basis = "名册未登记粮仓 / 渡口 / 城池节点与道路 / 水路折线边，拓扑输入不全；内核 SupplyLineConnectivity.evaluate 按登记数据裁决"
        return when (val outcome = SupplyLineConnectivity.Contract.evaluate(topology)) {
            is SupplyLineConnectivity.SupplyConnectivity.Supplied -> TopologyVerdict(
                state = "连通供足",
                reason = outcome.reason,
                nodes = outcome.nodes,
                gaps = emptyList(),
                cuts = outcome.cuts.map { "边 #${it.index} ${it.from}→${it.to}（${it.kind.label}）：${it.reason}" },
                basis = basis,
            )
            is SupplyLineConnectivity.SupplyConnectivity.Shortage -> TopologyVerdict(
                state = "运力短缺",
                reason = outcome.reason,
                nodes = outcome.nodes,
                gaps = outcome.gaps.map { "节点 ${it.nodeId} 缺 ${"%.1f".format(it.gap)}（需求 ${"%.1f".format(it.demand)} / 送达 ${"%.1f".format(it.delivered)}）" },
                cuts = outcome.cuts.map { "边 #${it.index} ${it.from}→${it.to}（${it.kind.label}）：${it.reason}" },
                basis = basis,
            )
            is SupplyLineConnectivity.SupplyConnectivity.Cut -> TopologyVerdict(
                state = "断供孤岛",
                reason = outcome.reason,
                nodes = outcome.nodes,
                gaps = emptyList(),
                cuts = outcome.cuts.map { "边 #${it.index} ${it.from}→${it.to}（${it.kind.label}）：${it.reason}" },
                basis = basis,
            )
            is SupplyLineConnectivity.SupplyConnectivity.InsufficientData -> TopologyVerdict(
                state = "数据不足",
                reason = outcome.reason,
                nodes = nodes.map { it.id },
                gaps = emptyList(),
                cuts = emptyList(),
                basis = basis,
            )
        }
    }

    // ── 水体 / 海峡断面判定 ────────────────────────────────────────────────────

    /** 水体断面封闭结论。 */
    data class CrossingVerdict(
        val state: String,
        val reason: String,
        val segments: List<String>,
        val basis: String,
    )

    /**
     * 涉渡 / 海峡断面判定。名册地形块只登记河流折线（渡口涉渡口径），未登记海域 / 海峡多边形；
     * 渡口可通性交 [WeatherRoadwaySpeedResolver.resolve] 按天候 + 路况裁决。海峡无 SEA 路径点
     * 可裁，显式标注内核无该断面数据，不猜可渡 / 阻断。
     */
    fun evaluateCrossing(def: CampaignDefinition): CrossingVerdict {
        val waterRegistered = def.terrain.rivers.isNotEmpty()
        val roadwayKind = when {
            def.terrain.rivers.isNotEmpty() -> WeatherRoadwaySpeedContract.RoadwayKind.FORD
            def.terrain.ridges.isNotEmpty() -> WeatherRoadwaySpeedContract.RoadwayKind.MOUNTAIN_PATH
            else -> WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY
        }
        val weather = WeatherRoadwaySpeedResolver.parseWeather(def.weather?.condition)
        val outcome = WeatherRoadwaySpeedResolver.resolve(weather, roadwayKind)

        val straitBasis = "名册未登记海域 / 海峡多边形，CampaignModeArbiter 无 SEA 路径点可裁，内核无海峡连通 / 阻断结论"
        if (!waterRegistered) {
            return CrossingVerdict(
                state = "未登记水体断面",
                reason = "地形块未登记河流 / 海峡水体，无渡口或海峡断面可裁",
                segments = emptyList(),
                basis = straitBasis,
            )
        }

        return when (outcome) {
            is WeatherRoadwaySpeedContract.SpeedOutcome.Passable -> CrossingVerdict(
                state = "渡口涉渡连通",
                reason = "渡口可涉：天候 / 路况系数 ${"%.2f".format(outcome.coefficient)}",
                segments = listOf("河流渡口段（FORD）"),
                basis = straitBasis,
            )
            is WeatherRoadwaySpeedContract.SpeedOutcome.Impassable -> CrossingVerdict(
                state = "渡口涉渡阻断",
                reason = outcome.reason,
                segments = listOf("河流渡口段（FORD）"),
                basis = straitBasis,
            )
            is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined -> CrossingVerdict(
                state = "数据不足",
                reason = outcome.reason,
                segments = listOf("河流渡口段（FORD）"),
                basis = straitBasis,
            )
        }
    }

    /** 事件动作中文标注（台账 / 相位回注共用；未知动作回退原始标签）。 */
    fun actionLabel(action: EventAction?): String = when (action) {
        EventAction.MORALE_CHANGE -> "变士气"
        EventAction.SURRENDER -> "投降"
        EventAction.SUPPLY_CUT -> "断补给"
        EventAction.SET_INTENT -> "变意图"
        EventAction.SET_TARGET -> "变目标"
        EventAction.STRENGTH_CHANGE -> "增损兵"
        EventAction.ROUT -> "击溃"
        EventAction.FIRE_ATTACK -> "火攻"
        EventAction.SIEGE_ENGINE -> "攻城械"
        EventAction.BREAKTHROUGH -> "突破"
        EventAction.NAVAL_ROUT -> "舟师溃"
        EventAction.DEFEND_FALL -> "城破失守"
        EventAction.FEIGNED_RETREAT -> "佯退"
        EventAction.AMBUSH -> "伏击"
        EventAction.FLANK -> "包抄"
        EventAction.CAPTURE -> "夺城"
        EventAction.ANNIHILATE -> "全歼"
        EventAction.RETREAT -> "撤退"
        EventAction.ESCAPE -> "脱走"
        null -> "未知"
    }
}
