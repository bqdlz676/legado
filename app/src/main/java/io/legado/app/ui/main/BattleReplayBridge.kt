package io.legado.app.ui.main

import io.legado.app.core.battle.sim.force.ForceFight
import io.legado.app.core.battle.sim.force.ForceSettler
import io.legado.app.core.battle.sim.round.RoundAggregator
import io.legado.app.core.battle.sim.round.RoundReport
import io.legado.app.core.battle.sim.turn.TurnPlan
import io.legado.app.core.battle.sim.turn.TurnScheduler
import io.legado.app.core.campaign.BattleOutcomeSummaryContract
import io.legado.app.core.campaign.BattleReplayTimelineAdvisor
import io.legado.app.core.campaign.BattleReplayTimelineContract
import io.legado.app.core.campaign.DefendHoldContract
import io.legado.app.core.campaign.InstructionExecutionContract
import io.legado.app.core.campaign.TurnAdvanceAdvisor
import io.legado.app.core.campaign.TurnAdvanceContract
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.Morale

/**
 * 战役沙盘 · 逐回合推演桥接层（app 侧纯 JVM，不引 android.*）。
 *
 * 职责：把战役名册 [CampaignDefinition] 喂给 core 三套真实内核逐回合推进——
 * 行动序排程 [TurnScheduler]、交手兵力结算 [ForceSettler]、回合战果汇总 [RoundAggregator]，
 * 再交终局判定 [TurnAdvanceAdvisor] 收口，最后由 [BattleReplayTimelineAdvisor] 编成回放时间轴。
 * 本层不造战果、不随机、不读时钟；内核任一闸门阻断都留痕进 [ReplayDeck.warnings]，不外抛异常。
 *
 * 为什么独立成件：Activity 只做装配与渲染，推演口径集中在此，便于后续单测逐例对账；
 * core 内部实现零改动，本层只消费其公开入口。
 */
object BattleReplayBridge {

    /** 单回合时长（毫秒）：时间轴帧间隔；纯推演不读真实时钟，仅用于帧时间戳递增。 */
    private const val STEP_MS: Long = 1_000L

    /** 推演回合上限收口：名册 duration 仅作参考，超过此值按上限裁，避免卡片列表失控。 */
    private const val MAX_ROUNDS_CAP: Int = 30

    /** 每回合每方补给消耗（补给单位，0..5 档）；确定性扣减，不引入随机补给事件。 */
    private const val SUPPLY_PER_TURN: Double = 1.0

    /** 士气降级门槛：单回合折损占比 ≥ 本值降一档；阈值对齐回放内核转折门槛 0.25。 */
    private const val MORALE_DROP_RATIO: Double = 0.25

    /**
     * 逐回合推演整局。返回 [ReplayDeck]：逐回合卡片 + 关键帧 + 终局结论 + 相位 / 史实对照 /
     * 占领台账 / 粮道拓扑 / 水体断面 + 兜底告警；任何异常由调用方 `runCatching` 兜住，
     * 本函数内部对内核各 sealed 分支逐态接战。
     *
     * @param rawJson 名册原始 JSON（供相位表解析；null / 空串回落空相位表，不外抛）
     */
    fun replay(def: CampaignDefinition, rawJson: String? = null): ReplayDeck {
        val sides = def.sides
        if (sides.isEmpty()) {
            return ReplayDeck(
                cards = emptyList(),
                keyframes = emptyList(),
                outcomeLabel = null,
                warnings = listOf("战役名册无阵营登记，回合推演暂缺"),
                events = emptyList(),
                phases = BattlePhaseBridge.parsePhases(rawJson, def.events),
                casualty = BattleOutlookBridge.compareCasualties(emptyList(), def),
                ledger = BattleOutlookBridge.captureLedger(def, emptyList(), null),
                topology = BattleOutlookBridge.evaluateTopology(def, emptyList()),
                crossing = BattleOutlookBridge.evaluateCrossing(def),
            )
        }

        val armiesBySide = def.armies.groupBy { it.sideId }
        val strength = sides.associate { side ->
            side.id to armiesBySide[side.id].orEmpty().sumOf { army -> army.strength }
        }.toMutableMap()
        val supply = sides.associate { side ->
            side.id to armiesBySide[side.id].orEmpty().sumOf { army -> army.supply.toDouble() }
        }.toMutableMap()
        val morale = sides.associate { side ->
            val worst = armiesBySide[side.id].orEmpty()
                .minByOrNull { it.morale.ordinal }?.morale ?: Morale.STEADY
            side.id to worst
        }.toMutableMap()

        val frames = mutableListOf<BattleReplayTimelineContract.ReplayTurnFrame>()
        val events = mutableListOf<BattleOutcomeSummaryContract.TurnEvent>()
        val linesByTurn = mutableMapOf<Int, List<ReplaySideLine>>()
        val geoByTurn = mutableMapOf<Int, List<BattleGeoBridge.GeoLineVerdict>>()
        val cityByTurn = mutableMapOf<Int, List<BattleGeoBridge.CityChangeView>>()
        val objectiveByTurn = mutableMapOf<Int, BattleGeoBridge.ObjectiveVerdict>()
        val warnings = mutableListOf<String>()
        var outcomeLabel: String? = null
        var lastRuntime: List<BattleGeoBridge.SideRuntime> = emptyList()
        val maxRounds = def.duration.coerceIn(1, MAX_ROUNDS_CAP)
        val nowMs = 0L // 内核不读时钟；留痕时刻由上层携带，纯推演取 0

        for (turn in 0 until maxRounds) {
            // ① 行动序排程（turn 包公开入口）：速度降序、同速典序；阻断 / 触上限留痕后收口。
            val tickets = sides.map { side ->
                val speed = armiesBySide[side.id].orEmpty()
                    .maxOfOrNull { it.type.speedBase } ?: 1.0
                TurnPlan.ActTicket(
                    actorId = side.id,
                    actorName = side.name.ifBlank { side.id },
                    factionId = side.id,
                    speed = speed.toInt().coerceAtLeast(1),
                )
            }
            when (val plan = TurnScheduler.plan(turn, maxRounds, tickets, nowMs)) {
                is TurnPlan.Blocked -> {
                    warnings += "第 $turn 回合行动序被拒：${plan.reason}"
                    break
                }
                is TurnPlan.LimitReached -> {
                    warnings += "第 $turn 回合已达回合上限 ${plan.maxRounds}，排程收口"
                    break
                }
                is TurnPlan.Scheduled -> Unit
            }

            // ② 逐对交手兵力结算（force 包公开入口）：攻方出力打伤守方，守方据险打伤攻方；
            //    折损不超本方在册兵力，剩余钳零。
            val paths = mutableListOf<RoundReport.RoundPath>()
            val settledLoss = sides.associate { it.id to 0.0 }.toMutableMap()
            for (i in sides.indices) {
                for (j in i + 1 until sides.size) {
                    val a = sides[i]
                    val b = sides[j]
                    val sideA = ForceFight.ForceSide(a.id, a.name, strength[a.id] ?: 0.0)
                    val sideB = ForceFight.ForceSide(b.id, b.name, strength[b.id] ?: 0.0)
                    when (val fight = ForceSettler.settle(sideA, sideB, nowMs = nowMs)) {
                        is ForceFight.Settled -> {
                            paths += RoundReport.RoundPath(
                                factionAId = a.id,
                                factionAName = a.name,
                                lossA = fight.attackerLoss,
                                factionBId = b.id,
                                factionBName = b.name,
                                lossB = fight.defenderLoss,
                            )
                            settledLoss[a.id] = (settledLoss[a.id] ?: 0.0) + fight.attackerLoss
                            settledLoss[b.id] = (settledLoss[b.id] ?: 0.0) + fight.defenderLoss
                        }
                        is ForceFight.Blocked -> {
                            warnings += "第 $turn 回合交手被拒：${fight.reason}"
                        }
                    }
                }
            }

            // ③ 本回合战果汇总（round 包公开入口）：多路路径并入阵营聚合表；阻断留痕，不并入坏路径。
            when (val report = RoundAggregator.aggregate(turn, paths, nowMs)) {
                is RoundReport.Blocked -> warnings += "第 $turn 回合战果汇总被拒：${report.reason}"
                is RoundReport.Summarized -> Unit
            }

            // ④ 更新运行态：兵力按结算折损钳零；补给逐回合确定性扣减；兵力残重或重创才降士气档。
            val sideLines = sides.map { side ->
                val before = strength[side.id] ?: 0.0
                val loss = settledLoss[side.id] ?: 0.0
                val after = (before - loss).coerceAtLeast(0.0)
                val supplyBefore = supply[side.id] ?: 0.0
                val supplyAfter = (supplyBefore - SUPPLY_PER_TURN).coerceAtLeast(0.0)
                val moraleBefore = morale[side.id] ?: Morale.STEADY
                val lossRatio = if (before > 0.0) loss / before else 0.0
                val moraleAfter = when {
                    after <= 0.0 -> Morale.BROKEN
                    lossRatio >= MORALE_DROP_RATIO -> moraleBefore.downgrade()
                    else -> moraleBefore
                }
                strength[side.id] = after
                supply[side.id] = supplyAfter
                morale[side.id] = moraleAfter
                ReplaySideLine(
                    sideId = side.id,
                    sideName = side.name.ifBlank { side.id },
                    strengthBefore = before,
                    strengthAfter = after,
                    strengthLoss = loss,
                    moraleBefore = moraleBefore,
                    moraleAfter = moraleAfter,
                    supplyBefore = supplyBefore,
                    supplyAfter = supplyAfter,
                )
            }

            // ④·五 地理裁决 / 城池易手 / 目标判定：交纯 JVM 桥接层按名册真实数据折视图；
            // 内核闸门阻断落「数据不足」视图，不外抛。
            val runtime = sides.map { side ->
                val line = sideLines.first { it.sideId == side.id }
                BattleGeoBridge.SideRuntime(
                    sideId = side.id,
                    sideName = side.name.ifBlank { side.id },
                    strengthAfter = line.strengthAfter,
                    morale = line.moraleAfter,
                    supplyAfter = line.supplyAfter,
                    armies = armiesBySide[side.id].orEmpty(),
                )
            }
            lastRuntime = runtime
            val geoLines = BattleGeoBridge.assess(def, runtime, turn)
            val cityViews = BattleGeoBridge.cityChangesFor(def, turn)
            val coreCityChanges = cityViews.map {
                BattleOutcomeSummaryContract.CityChange(
                    cityId = it.cityId,
                    cityName = it.cityName,
                    fromSideId = it.fromSideId,
                    toSideId = it.toSideId,
                    turn = turn,
                )
            }
            val objective = BattleGeoBridge.assessObjective(def, runtime)

            // ⑤ 终局判定（campaign TurnAdvance 契约公开入口）：每回合都查，命中即收场。
            val records = sides.map { side ->
                val line = sideLines.first { it.sideId == side.id }
                TurnAdvanceContract.SideTurnRecord(
                    sideId = side.id,
                    sideName = side.name.ifBlank { side.id },
                    strengthBefore = line.strengthBefore,
                    strengthAfter = line.strengthAfter,
                    moraleBefore = DefendHoldContract.MoraleGrade.valueOf(line.moraleBefore.name),
                    moraleAfter = DefendHoldContract.MoraleGrade.valueOf(line.moraleAfter.name),
                    supplyBefore = line.supplyBefore,
                    supplyAfter = line.supplyAfter,
                    withdrawn = false,
                    combatReady = line.strengthAfter > 0.0,
                )
            }
            val snapshot = TurnAdvanceContract.TurnAdvanceSnapshot(
                phase = InstructionExecutionContract.CampaignPhase.ONGOING,
                turn = turn,
                duration = maxRounds,
                objectiveAchieved = objective.held == true,
                stalemateTurns = 0,
                sides = records,
            )
            val outcome = TurnAdvanceAdvisor.advance(snapshot)

            val frame = BattleReplayTimelineContract.ReplayTurnFrame(
                turn = turn,
                timestamp = turn * STEP_MS,
                durationMillis = STEP_MS,
                sides = sideLines.map {
                    BattleReplayTimelineContract.ReplaySideSnapshot(
                        sideId = it.sideId,
                        sideName = it.sideName,
                        strength = it.strengthAfter,
                        supply = it.supplyAfter,
                    )
                },
                cityChanges = coreCityChanges,
                terminal = outcome is TurnAdvanceContract.TurnOutcome.Ended,
                note = outcome.noteText(),
            )
            frames += frame
            linesByTurn[turn] = sideLines
            geoByTurn[turn] = geoLines
            cityByTurn[turn] = cityViews
            objectiveByTurn[turn] = objective
            events += BattleOutcomeSummaryContract.TurnEvent(
                turn = turn,
                sides = sideLines.map {
                    BattleOutcomeSummaryContract.SideTurnSnapshot(
                        sideId = it.sideId,
                        sideName = it.sideName,
                        strengthBefore = it.strengthBefore,
                        strengthAfter = it.strengthAfter,
                        supplyBefore = it.supplyBefore,
                        supplyAfter = it.supplyAfter,
                        unit = "队",
                    )
                },
                cityChanges = coreCityChanges,
                objectiveAchieved = objective.held,
            )

            when (outcome) {
                is TurnAdvanceContract.TurnOutcome.Ended -> {
                    outcomeLabel = "${endTypeLabel(outcome.type)}：${outcome.reason}"
                    break
                }
                is TurnAdvanceContract.TurnOutcome.Blocked -> {
                    warnings += "回合推进阻断：${outcome.reason}"
                    break
                }
                is TurnAdvanceContract.TurnOutcome.Continuing -> Unit
            }
        }

        // ⑥ 回放时间轴编轴（replay timeline 契约公开入口）：连续 / 稀疏 / 空 / 数据不足四态逐态接战。
        val result = BattleReplayTimelineAdvisor.build(frames)
        val cards = mutableListOf<ReplayCard>()
        when (result) {
            is BattleReplayTimelineContract.BattleReplayResult.Timeline -> {
                cards += result.frames.map { frame ->
                    ReplayCard(
                        turn = frame.turn,
                        sideLines = linesByTurn[frame.turn].orEmpty(),
                        note = frame.note,
                        stateLabel = result.keyframes.firstOrNull { it.turn == frame.turn }
                            ?.let { "【${it.label}】${it.description}" },
                        geoLines = geoByTurn[frame.turn].orEmpty(),
                        cityChanges = cityByTurn[frame.turn].orEmpty(),
                        objective = objectiveByTurn[frame.turn],
                    )
                }
            }
            is BattleReplayTimelineContract.BattleReplayResult.SparseTimeline -> {
                cards += result.frames.map { frame ->
                    ReplayCard(
                        turn = frame.turn,
                        sideLines = linesByTurn[frame.turn].orEmpty(),
                        note = frame.note,
                        stateLabel = null,
                        geoLines = geoByTurn[frame.turn].orEmpty(),
                        cityChanges = cityByTurn[frame.turn].orEmpty(),
                        objective = objectiveByTurn[frame.turn],
                    )
                }
                // 稀疏段：缺回合逐项列明，不跳过、不靠已得帧冒充连续。
                warnings += result.missing
            }
            BattleReplayTimelineContract.BattleReplayResult.Empty -> {
                warnings += "回放帧表为空，无可展示回合"
            }
            is BattleReplayTimelineContract.BattleReplayResult.InsufficientData -> {
                warnings += "回放数据不足：${result.reason}"
            }
        }

        val keyframes = when (result) {
            is BattleReplayTimelineContract.BattleReplayResult.Timeline -> result.keyframes
            else -> emptyList()
        }.map { keyframe ->
            "${keyframe.label}（回合 ${keyframe.turn}）：${keyframe.description}"
        }

        // 相位表 / 史实对照 / 占领台账 / 粮道拓扑 / 水体断面：交独立桥接层按内核公开入口裁决；
        // 名册缺登记项落显式数据不足视图，不补默认连通 / 吻合结论。
        val phases = BattlePhaseBridge.parsePhases(rawJson, def.events)
        val lastTurn = events.lastOrNull()?.turn
        val casualty = BattleOutlookBridge.compareCasualties(events, def)
        val ledger = BattleOutlookBridge.captureLedger(def, cityByTurn.values.flatten(), lastTurn)
        val topology = BattleOutlookBridge.evaluateTopology(def, lastRuntime)
        val crossing = BattleOutlookBridge.evaluateCrossing(def)

        return ReplayDeck(
            cards = cards,
            keyframes = keyframes,
            outcomeLabel = outcomeLabel,
            warnings = warnings,
            events = events,
            objective = objectiveByTurn.values.lastOrNull(),
            cityChanges = cityByTurn.values.flatten(),
            phases = phases,
            casualty = casualty,
            ledger = ledger,
            topology = topology,
            crossing = crossing,
        )
    }

    /** 终局类型中文标注：core 枚举只收口类型，标签映射归上层视觉侧。 */
    private fun endTypeLabel(type: TurnAdvanceContract.EndType): String = when (type) {
        TurnAdvanceContract.EndType.OBJECTIVE_MET -> "目标达成"
        TurnAdvanceContract.EndType.ANNIHILATED -> "全军覆没"
        TurnAdvanceContract.EndType.MUTUAL_WITHDRAWAL -> "双方撤离"
        TurnAdvanceContract.EndType.TIMEOUT -> "超时收场"
        TurnAdvanceContract.EndType.STALEMATE -> "僵持收场"
    }

    /** 推进结论留痕：继续取 note，终局 / 阻断取 reason；供帧备注与卡片回读。 */
    private fun TurnAdvanceContract.TurnOutcome.noteText(): String? = when (this) {
        is TurnAdvanceContract.TurnOutcome.Continuing -> note
        is TurnAdvanceContract.TurnOutcome.Ended -> reason
        is TurnAdvanceContract.TurnOutcome.Blocked -> reason
    }
}

/** 单回合卡片一行：某阵营本回合前后兵力 / 折损 / 士气 / 补给。 */
data class ReplaySideLine(
    val sideId: String,
    val sideName: String,
    val strengthBefore: Double,
    val strengthAfter: Double,
    val strengthLoss: Double,
    val moraleBefore: Morale,
    val moraleAfter: Morale,
    val supplyBefore: Double,
    val supplyAfter: Double,
)

/**
 * 逐回合卡片：一回合一张；[note] 为内核留痕 / 事件短句；[stateLabel] 为终局 / 转折标注。
 * [geoLines] 为本回合四路地理裁决；[cityChanges] 为本回合城池易手；[objective] 为目标条件求值。
 */
data class ReplayCard(
    val turn: Int,
    val sideLines: List<ReplaySideLine>,
    val note: String?,
    val stateLabel: String?,
    val geoLines: List<BattleGeoBridge.GeoLineVerdict>,
    val cityChanges: List<BattleGeoBridge.CityChangeView>,
    val objective: BattleGeoBridge.ObjectiveVerdict?,
)

/**
 * 整局回放装配结果。
 *
 * @param cards 逐回合卡片（真实产出，非单回合快照复制）
 * @param keyframes 开战 / 转折 / 失守 / 终局关键帧标注
 * @param outcomeLabel 终局判定结论；null = 未出终局
 * @param warnings 缺回合 / 内核阻断 / 数据不足逐项告警，供面板如实标注
 * @param events 逐回合战果事件表，交战果汇总与战报装配复用
 * @param objective 末回合目标条件求值；null = 未出目标判定
 * @param cityChanges 全局城池易手全表（按回合顺序）
 */
data class ReplayDeck(
    val cards: List<ReplayCard>,
    val keyframes: List<String>,
    val outcomeLabel: String?,
    val warnings: List<String>,
    val events: List<BattleOutcomeSummaryContract.TurnEvent>,
    val objective: BattleGeoBridge.ObjectiveVerdict? = null,
    val cityChanges: List<BattleGeoBridge.CityChangeView> = emptyList(),
    /** 名册相位表（对峙 / 接战 / 围城 / 火攻…），逐相附事件；空表 = 名册未登记相位。 */
    val phases: List<BattlePhaseBridge.PhaseView> = emptyList(),
    /** 史实伤亡区间对照结论；无基准 / 部分汇总 / 硬冲突 / 数据不足四态。 */
    val casualty: BattleOutlookBridge.CasualtyVerdict? = null,
    /** 占领回合台账（易手回合 + 连续占领回合 + 阈值是否达成）。 */
    val ledger: List<BattleOutlookBridge.CaptureEntry> = emptyList(),
    /** 粮道补给线拓扑连通 / 阻断结论。 */
    val topology: BattleOutlookBridge.TopologyVerdict? = null,
    /** 水体 / 海峡断面判定结论。 */
    val crossing: BattleOutlookBridge.CrossingVerdict? = null,
)
