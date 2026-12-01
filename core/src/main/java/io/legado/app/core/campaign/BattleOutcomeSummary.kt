package io.legado.app.core.campaign

/**
 * 战役沙盘 · 一局推演战果统计与史实偏差标注内核（纯 JVM，功能侧冻结项）。
 *
 * 边界口径同 [TurnAdvanceContract]：本契约只声明不可变回合事件 [TurnEvent]、阵营回合快照
 * [SideTurnSnapshot]、城池易手 [CityChange]、史实基准 [HistoricalBaseline]、汇总战果
 * [BattleSummary]、偏差记录 [Deviation] 与四态封闭结论 [BattleOutcomeResult]；战报卡排版、
 * 偏差高亮渲染、回放入口归上层与视觉侧，core 零 `android.*` / `io.legado.app.ui.*` import
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕落文切片口径：「伤亡 = 兵力平方之比（兰彻斯特简化），败方后撤 1 格 + 士气下降」
 * （`docs/落文-原文/落文-原文-06-四渡赤水引擎.md:86`）；切片只给接战伤亡口径，未给史实比对
 * 档位与偏差分级；下列区间比对口径、超界倍率与等级收口逐条写在 [Contract] 常量 KDoc 里，
 * 供 B 段对照战例复核。
 *
 * 〔只读衔接既有契约〕本内核不重复拆回合推进 / 守备 / 行军口径：终局胜败只消费各回合快照的
 * 兵力前后值做汇总，不二次裁决终局类型；士气档、阶段枚举等复用归既有契约，本文件不建第二套。
 * 既有契约文件本单不改一字。
 *
 * 〔结论优先级·写死〕数据闸门 → 基准合法性闸门 → 单位一致性闸门 → 汇总算账 → 缺回合 / 缺基准
 * 落部分汇总 → 胜败颠倒硬冲突 → 史实偏差分级记账；先命中先返回，不随机抽签、不按阵营顺序投票。
 *
 * 〔边界口径·冻结〕空回合表、回合号为负 / 重复、阵营标识空白、兵力或补给为负、伤亡为负
 * （after > before）、基准区间倒挂（min > max）、单位标识不一致、基准胜方与败方同体 →
 * [BattleOutcomeResult.InsufficientData]；缺回合或缺基准 → [BattleOutcomeResult.Partial]；
 * 胜败颠倒等硬冲突 → [BattleOutcomeResult.Contradicted]；不抛异常、不猜最近阵营、不用默认
 * 「与史实吻合」兜底。
 */
interface BattleOutcomeSummaryContract {

    /**
     * 单阵营回合快照：不可变纯数据；汇总函数只持引用读取，损耗按 before - after 结算，
     * 不就地改字段。
     *
     * @param sideId 阵营标识；空白串不进汇总，落 InsufficientData
     * @param sideName 阵营可读名（仅用于结论描述回源，不参与裁决）
     * @param strengthBefore 回合结算前可战规模（[unit] 计）；必须 ≥ 0
     * @param strengthAfter 回合结算后可战规模；必须 ≥ 0，且不得大于 before（负伤亡拒绝）
     * @param supplyBefore 结算前补给存量（[unit] 计）；必须 ≥ 0
     * @param supplyAfter 结算后补给存量；必须 ≥ 0
     * @param unit 计量单位标识（如「人」「队」「日」）；空白串落 InsufficientData，
     *        与基准单位不一致同样落数据不足，不做单位换算
     */
    data class SideTurnSnapshot(
        val sideId: String,
        val sideName: String,
        val strengthBefore: Double,
        val strengthAfter: Double,
        val supplyBefore: Double,
        val supplyAfter: Double,
        val unit: String,
    )

    /**
     * 城池易手记录：不可变纯数据。
     *
     * @param cityId 城池标识；空白串不进汇总，落 InsufficientData
     * @param cityName 城池可读名（仅用于描述回源）
     * @param fromSideId 易手前归属；null 表示无主（初始无人据守或撤离后空城）
     * @param toSideId 易手后归属；null 表示撤离后空城
     * @param turn 易手发生回合号；回源核对用，不参与裁决
     */
    data class CityChange(
        val cityId: String,
        val cityName: String,
        val fromSideId: String?,
        val toSideId: String?,
        val turn: Int,
    )

    /**
     * 单回合事件：不可变。一局推演由按回合排列的事件表构成；事件表为空即空回合分支。
     *
     * @param turn 回合号；必须 ≥ 0，同一局内不得重复
     * @param sides 本回合参战阵营快照表；空表落 InsufficientData
     * @param cityChanges 本回合发生的城池易手表；无易手可为空表
     * @param objectiveAchieved 既定目标是否已达成；null = 达成标志缺位，汇总记为缺位，
     *        不补默认未达成
     */
    data class TurnEvent(
        val turn: Int,
        val sides: List<SideTurnSnapshot>,
        val cityChanges: List<CityChange>,
        val objectiveAchieved: Boolean?,
    )

    /**
     * 单阵营伤亡史实区间（闭区间 [minLoss, maxLoss]，与基准同单位）。
     *
     * @param sideId 对照阵营标识；基准中引用而推演未出现的阵营，按零损耗记账并出偏差条目
     * @param minLoss 史实损耗下界（含）；必须 ≥ 0 且 ≤ [maxLoss]
     * @param maxLoss 史实损耗上界（含）；必须 ≥ [minLoss]，倒挂落 InsufficientData
     */
    data class CasualtyBaseline(
        val sideId: String,
        val minLoss: Double,
        val maxLoss: Double,
    )

    /**
     * 史实基准：不可变。缺失比对维度以 null / 空表表示，不补默认值；基准整体缺位时
     * 汇总落 [BattleOutcomeResult.Partial]，不做偏差比对。
     *
     * @param expectedWinnerSideId 史实胜方阵营标识；null = 基准未给胜方，不做胜败颠倒比对
     * @param expectedLoserSideId 史实败方阵营标识；null = 基准未给败方，不做胜败颠倒比对
     * @param casualtyIntervals 各阵营伤亡史实区间表；空表 = 基准未给伤亡口径
     * @param expectedCityHoldings 终局城池归属基准：cityId → 应有归属（null = 应为无主）；
     *        空表 = 基准未给城池口径
     * @param expectedObjectiveAchieved 史实目标达成口径；null = 基准未给达成条件
     * @param unit 基准计量单位；必须与推演各阵营单位一致，不一致落 InsufficientData
     */
    data class HistoricalBaseline(
        val expectedWinnerSideId: String?,
        val expectedLoserSideId: String?,
        val casualtyIntervals: List<CasualtyBaseline>,
        val expectedCityHoldings: Map<String, String?>,
        val expectedObjectiveAchieved: Boolean?,
        val unit: String,
    )

    /**
     * 汇总战果：不可变纯数据；供战报卡与史实偏差比对消费，不持有任何运行时状态。
     *
     * @param turnCount 纳入汇总的回合事件条数
     * @param firstTurn 首个回合号；空表已在闸门拦截，此处必有值
     * @param lastTurn 末个回合号
     * @param durationTurns 持续回合数（= 末回合号 - 首回合号 + 1）；用于战报「历时 N 回合」
     * @param sideLosses 各阵营累计兵力损耗（before - after 逐回合求和），单位随基准口径
     * @param sideSupplyLeft 各阵营末回合补给余量
     * @param sideNames 阵营标识 → 可读名，描述回源用
     * @param cityChanges 按回合顺序展开的城池易手全表
     * @param finalHoldings 终局城池归属：cityId → 末态归属（null = 空城）
     * @param repeatedTradeCityIds 发生反复易手的城池标识表（相邻两次易手归属不同即记一次反复）
     * @param objectiveAchieved 目标达成口径；取末回合非缺位标志，全程缺位为 null
     * @param winnerSideId 推演胜方（末态兵力最高且严格高于最低者）；平局 / 单方会战为 null
     * @param loserSideId 推演败方（末态兵力最低且严格低于最高者）；平局 / 单方会战为 null
     */
    data class BattleSummary(
        val turnCount: Int,
        val firstTurn: Int,
        val lastTurn: Int,
        val durationTurns: Int,
        val sideLosses: Map<String, Double>,
        val sideSupplyLeft: Map<String, Double>,
        val sideNames: Map<String, String>,
        val cityChanges: List<CityChange>,
        val finalHoldings: Map<String, String?>,
        val repeatedTradeCityIds: List<String>,
        val objectiveAchieved: Boolean?,
        val winnerSideId: String?,
        val loserSideId: String?,
    )

    /** 偏差类别封闭枚举：伤亡超界 / 伤亡偏低 / 城池归属 / 反复易手 / 目标达成不符。 */
    enum class DeviationCategory {
        /** 伤亡超出史实区间上界。 */
        CASUALTY_OVER,

        /** 伤亡低于史实区间下界（损耗明显轻于史实）。 */
        CASUALTY_UNDER,

        /** 终局城池归属与基准不符，或基准城池未在推演中出现。 */
        CITY_HOLDING,

        /** 城池在一局内反复易手。 */
        CITY_REPEAT_TRADE,

        /** 目标达成与否与基准口径不符。 */
        OBJECTIVE_MISMATCH,
    }

    /**
     * 偏差等级封闭枚举：从吻合到严重四级；命中硬冲突（胜败颠倒）不走本等级，
     * 直接落 [BattleOutcomeResult.Contradicted]。
     */
    enum class DeviationLevel {
        /** 与史实吻合：区间内 / 归属一致，不出偏差条目。 */
        MATCH,

        /** 轻微偏差：伤亡低于下限、城池反复易手、基准城池未出现等可解释偏移。 */
        MINOR,

        /** 中度偏差：伤亡小幅超界、目标达成口径不符。 */
        MODERATE,

        /** 严重偏差：伤亡大幅超界、终局城池归属与基准相反。 */
        SEVERE,
    }

    /**
     * 单条史实偏差：类别 + 等级 + 目标标识 + 中文描述；列表按类别 / 目标标识确定性排序，
     * 同一份输入两次汇总的偏差表顺序一致。
     *
     * @param category 偏差类别
     * @param level 偏差等级
     * @param targetId 对照对象标识（阵营 / 城池），回源定位用
     * @param description 中文短句，可直接进战报卡偏差栏
     */
    data class Deviation(
        val category: DeviationCategory,
        val level: DeviationLevel,
        val targetId: String,
        val description: String,
    )

    /**
     * 四态封闭结论：汇总 / 部分汇总 / 硬冲突 / 数据不足，互斥，禁 null 兜底。
     * 上层按 sealed 分支逐态接战，不得把任一态解释为「与史实吻合」。
     */
    sealed interface BattleOutcomeResult {

        /**
         * 汇总完成：回合与基准齐备且无硬冲突；[deviations] 为比对出的偏差表，
         * 吻合项不出条目（空表即全程吻合）。
         */
        data class Summarized(
            val summary: BattleSummary,
            val deviations: List<Deviation>,
        ) : BattleOutcomeResult

        /**
         * 部分汇总：缺回合或缺基准；[summary] 按现有数据先算账，[missing] 逐项列明缺什么，
         * [reason] 说明部分汇总口径。上层可展示「待补」标注，不得补默认基准。
         */
        data class Partial(
            val summary: BattleSummary,
            val missing: List<String>,
            val reason: String,
        ) : BattleOutcomeResult

        /**
         * 硬冲突：与史实硬口径相悖（如胜败颠倒）；[reasons] 逐条写明冲突点，
         * 不再附偏差分级——硬冲突优先于中度 / 严重偏差记账。
         */
        data class Contradicted(
            val reasons: List<String>,
        ) : BattleOutcomeResult

        /**
         * 数据不足：空回合、负伤亡、区间倒挂、单位不一致等非法 / 缺位输入；
         * 上层必须走待补数据 / 重判分支，不得把本态解释为「战局平稳」。
         */
        data class InsufficientData(
            val reason: String,
        ) : BattleOutcomeResult
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 伤亡超界中度倍率：实际损耗 > 区间上界，但 ≤ 上界 × 本值记 MODERATE；
         * 超过本倍率记 SEVERE。
         *
         * 依据：切片未给超界档位，按上界 25% 以内为「小幅超界」推演取 1.25；
         * 倍率集中此处，不在分支里散落 1.25 魔法数，B 段对照战例复核。
         */
        const val CASUALTY_MODERATE_RATIO: Double = 1.25

        /**
         * 纯函数汇总：回合事件表 + 史实基准 → 四态封闭结论。
         *
         * 校验顺序：空回合闸门 → 逐回合字段闸门 → 基准合法性闸门 → 单位一致性闸门 →
         * 汇总算账 → 缺回合 / 缺基准部分汇总 → 胜败颠倒硬冲突 → 偏差分级记账；
         * 任一前置边界命中即返回对应封闭态，不继续改下游字段。本函数纯：不读时钟、
         * 不读平台状态、不抛运行时异常。
         *
         * @param events 逐回合事件表；空表落 InsufficientData
         * @param baseline 史实基准；null = 缺基准，落 Partial 不做比对
         */
        fun summarize(
            events: List<TurnEvent>,
            baseline: HistoricalBaseline?,
        ): BattleOutcomeResult {
            // 闸门①：空回合。无任何回合记录时不算「战事平稳」，显式落数据不足。
            if (events.isEmpty()) {
                return BattleOutcomeResult.InsufficientData("回合记录为空，无法汇总战果")
            }

            // 闸门②：逐回合字段合法性（负伤亡 / 负值 / 空白标识 / 重复回合号等）。
            val eventIssue = validateEvents(events)
            if (eventIssue != null) {
                return BattleOutcomeResult.InsufficientData(eventIssue)
            }

            // 闸门③：基准合法性。基准缺位不阻断算账，后续落 Partial；基准在但非法，拒绝汇总。
            if (baseline != null) {
                val baselineIssue = validateBaseline(baseline)
                if (baselineIssue != null) {
                    return BattleOutcomeResult.InsufficientData(baselineIssue)
                }
                val unitIssue = validateUnitConsistency(events, baseline)
                if (unitIssue != null) {
                    return BattleOutcomeResult.InsufficientData(unitIssue)
                }
            } else {
                // 基准缺位时仍在阵营之间自查单位，避免同一局混记两种单位。
                val internalUnitIssue = validateInternalUnit(events)
                if (internalUnitIssue != null) {
                    return BattleOutcomeResult.InsufficientData(internalUnitIssue)
                }
            }

            val summary = buildSummary(events)
            val missingTurns = findMissingTurns(events)

            // 闸门④：缺基准。基准整体缺位 → 部分汇总，缺失项列明，不做史实比对。
            if (baseline == null) {
                val missing = missingTurns +
                    "史实基准（伤亡区间 / 城池归属 / 胜方归属 / 目标达成口径）"
                return BattleOutcomeResult.Partial(
                    summary = summary,
                    missing = missing,
                    reason = "未提供史实基准，战果已按现有回合汇总，未做史实偏差比对",
                )
            }

            // 闸门⑤：缺回合。回合号在首末之间断档 → 部分汇总，已得战果随附。
            if (missingTurns.isNotEmpty()) {
                return BattleOutcomeResult.Partial(
                    summary = summary,
                    missing = missingTurns,
                    reason = "回合号不连续，部分回合记录缺失，战果按现有回合汇总",
                )
            }

            // 基准在但未填任何比对维度：显式落部分汇总，不静默当作全程吻合。
            if (!baseline.hasComparisonDimension()) {
                return BattleOutcomeResult.Partial(
                    summary = summary,
                    missing = listOf("史实基准未填写任何比对维度（伤亡 / 城池 / 胜败 / 目标）"),
                    reason = "基准为空口径，战果已汇总但无可比对的史实项",
                )
            }

            // 闸门⑥：硬冲突优先于偏差记账。胜败颠倒属硬冲突，不进偏差分级。
            val contradictions = detectContradictions(summary, baseline)
            if (contradictions.isNotEmpty()) {
                return BattleOutcomeResult.Contradicted(contradictions)
            }

            val deviations = compareWithBaseline(summary, baseline)
            return BattleOutcomeResult.Summarized(summary, deviations)
        }

        /**
         * 回合表合法性闸门：返回中文理由字符串即数据不足；返回 null 表示字段齐备可算账。
         * 校验只认快照原值，不补默认值、不猜缺失阵营。
         */
        private fun validateEvents(events: List<TurnEvent>): String? {
            val seenTurns = mutableSetOf<Int>()
            for (event in events) {
                if (event.turn < 0) {
                    return "回合号为负（${event.turn}），事件数据异常"
                }
                if (!seenTurns.add(event.turn)) {
                    return "回合号 ${event.turn} 重复登记，事件数据异常"
                }
                if (event.sides.isEmpty()) {
                    return "回合 ${event.turn} 无阵营记录，无法汇总该回合战果"
                }

                val seenSideIds = mutableSetOf<String>()
                for (side in event.sides) {
                    val sideId = side.sideId.trim()
                    if (sideId.isEmpty()) {
                        return "回合 ${event.turn} 存在阵营标识空白的记录，战果无法归属"
                    }
                    if (!seenSideIds.add(sideId)) {
                        return "回合 ${event.turn} 阵营「$sideId」重复登记，事件数据异常"
                    }
                    if (side.strengthBefore < 0.0 || side.strengthAfter < 0.0) {
                        return "回合 ${event.turn} 阵营「${side.sideName}」兵力为负" +
                            "（前 ${side.strengthBefore} / 后 ${side.strengthAfter}），数据异常"
                    }
                    if (side.supplyBefore < 0.0 || side.supplyAfter < 0.0) {
                        return "回合 ${event.turn} 阵营「${side.sideName}」补给为负" +
                            "（前 ${side.supplyBefore} / 后 ${side.supplyAfter}），数据异常"
                    }
                    // 负伤亡拒绝：after > before 记为兵力反增，损耗为负，不按增援折损入账。
                    val loss = side.strengthBefore - side.strengthAfter
                    if (loss < 0.0) {
                        return "回合 ${event.turn} 阵营「${side.sideName}」伤亡记账为负" +
                            "（前 ${side.strengthBefore} / 后 ${side.strengthAfter}），数据异常"
                    }
                    if (side.unit.isBlank()) {
                        return "回合 ${event.turn} 阵营「${side.sideName}」计量单位标识为空"
                    }
                }

                for (change in event.cityChanges) {
                    if (change.cityId.isBlank()) {
                        return "回合 ${event.turn} 存在城池标识空白的易手记录，归属无法核对"
                    }
                }
            }
            return null
        }

        /** 基准合法性闸门：区间倒挂 / 负下界 / 胜方败方同体 / 单位空白，返回中文理由即阻断。 */
        private fun validateBaseline(baseline: HistoricalBaseline): String? {
            if (baseline.unit.isBlank()) {
                return "史实基准计量单位标识为空，无法与推演口径比对"
            }
            for (interval in baseline.casualtyIntervals) {
                if (interval.sideId.isBlank()) {
                    return "基准伤亡区间存在阵营标识空白的记录"
                }
                if (interval.minLoss < 0.0 || interval.maxLoss < 0.0) {
                    return "基准阵营「${interval.sideId}」伤亡区间为负" +
                        "（下 ${interval.minLoss} / 上 ${interval.maxLoss}），数据异常"
                }
                // 区间倒挂：下界高于上界，显式拒绝，不按窄端夹取兜底。
                if (interval.minLoss > interval.maxLoss) {
                    return "基准阵营「${interval.sideId}」伤亡区间倒挂" +
                        "（下界 ${interval.minLoss} > 上界 ${interval.maxLoss}），数据异常"
                }
            }
            val winner = baseline.expectedWinnerSideId?.trim().orEmpty()
            val loser = baseline.expectedLoserSideId?.trim().orEmpty()
            if (winner.isNotEmpty() && loser.isNotEmpty() && winner == loser) {
                return "基准胜方与败方为同一阵营「$winner」，史实口径自相矛盾"
            }
            return null
        }

        /** 单位一致性闸门：基准单位与推演各阵营单位必须逐字相等，不做人 / 队换算。 */
        private fun validateUnitConsistency(
            events: List<TurnEvent>,
            baseline: HistoricalBaseline,
        ): String? {
            for (event in events) {
                for (side in event.sides) {
                    if (side.unit.trim() != baseline.unit.trim()) {
                        return "计量单位不一致：推演阵营「${side.sideName}」记为「${side.unit}」，" +
                            "基准记为「${baseline.unit}」，未提供换算口径"
                    }
                }
            }
            return null
        }

        /** 基准缺位时的阵营间单位自查：同一局内各阵营单位必须一致。 */
        private fun validateInternalUnit(events: List<TurnEvent>): String? {
            val units = events.flatMap { it.sides.map { side -> side.unit.trim() } }.toSet()
            if (units.size > 1) {
                return "同一局推演内计量单位不一致：${units.joinToString(" / ")}，未提供换算口径"
            }
            return null
        }

        /** 汇总算账：按回合顺序累计损耗 / 补给 / 城池归属 / 反复易手 / 胜败方。纯函数无附加状态。 */
        private fun buildSummary(events: List<TurnEvent>): BattleSummary {
            val ordered = events.sortedBy { it.turn }
            val sideLosses = mutableMapOf<String, Double>()
            val sideSupplyLeft = mutableMapOf<String, Double>()
            val sideNames = mutableMapOf<String, String>()
            val holdings = mutableMapOf<String, String?>()
            val changeCounts = mutableMapOf<String, Int>()
            val lastOwnerByCity = mutableMapOf<String, String?>()
            var objective: Boolean? = null

            for (event in ordered) {
                for (side in event.sides) {
                    val loss = side.strengthBefore - side.strengthAfter
                    sideLosses[side.sideId] = (sideLosses[side.sideId] ?: 0.0) + loss
                    sideSupplyLeft[side.sideId] = side.supplyAfter
                    sideNames[side.sideId] = side.sideName
                }
                for (change in event.cityChanges) {
                    holdings[change.cityId] = change.toSideId
                    val previous = lastOwnerByCity[change.cityId]
                    if (previous != change.toSideId) {
                        changeCounts[change.cityId] = (changeCounts[change.cityId] ?: 0) + 1
                    }
                    lastOwnerByCity[change.cityId] = change.toSideId
                }
                if (event.objectiveAchieved != null) {
                    objective = event.objectiveAchieved
                }
            }

            val repeatedTradeCityIds = changeCounts.filterValues { it >= 2 }.keys.sorted()

            val winnerLoser = deriveWinnerLoser(ordered.last().sides)
            val firstTurn = ordered.first().turn
            val lastTurn = ordered.last().turn

            return BattleSummary(
                turnCount = ordered.size,
                firstTurn = firstTurn,
                lastTurn = lastTurn,
                durationTurns = lastTurn - firstTurn + 1,
                sideLosses = sideLosses.toMap(),
                sideSupplyLeft = sideSupplyLeft.toMap(),
                sideNames = sideNames.toMap(),
                cityChanges = ordered.flatMap { it.cityChanges },
                finalHoldings = holdings.toMap(),
                repeatedTradeCityIds = repeatedTradeCityIds,
                objectiveAchieved = objective,
                winnerSideId = winnerLoser.first,
                loserSideId = winnerLoser.second,
            )
        }

        /**
         * 胜败方推导：末态兵力严格最高者为胜方、严格最低者为败方；平局（最高 = 最低）
         * 或单方会战不判胜败，双 null。推导只用于硬冲突比对，不回写终局裁决。
         */
        private fun deriveWinnerLoser(
            finalSides: List<SideTurnSnapshot>,
        ): Pair<String?, String?> {
            if (finalSides.size < 2) {
                return null to null
            }
            val strongest = finalSides.maxByOrNull { it.strengthAfter } ?: return null to null
            val weakest = finalSides.minByOrNull { it.strengthAfter } ?: return null to null
            if (strongest.strengthAfter <= weakest.strengthAfter) {
                return null to null
            }
            return strongest.sideId to weakest.sideId
        }

        /** 缺回合扫描：首末回合号之间未出现的回合逐项列明；连续无断档返回空表。 */
        private fun findMissingTurns(events: List<TurnEvent>): List<String> {
            val turns = events.map { it.turn }.toSet()
            val first = turns.minOrNull() ?: return emptyList()
            val last = turns.maxOrNull() ?: return emptyList()
            return (first..last).filter { it !in turns }.map { "回合 $it 记录缺失" }
        }

        /** 基准是否含任一可比对维度；全空口径不落偏差记账，改落部分汇总。 */
        private fun HistoricalBaseline.hasComparisonDimension(): Boolean =
            expectedWinnerSideId != null || expectedLoserSideId != null ||
                casualtyIntervals.isNotEmpty() || expectedCityHoldings.isNotEmpty() ||
                expectedObjectiveAchieved != null

        /**
         * 硬冲突扫描：基准胜 / 败方与推演胜 / 败方逐一比对；任一侧双方皆非 null 且标识不符，
         * 记一条中文冲突理由。推演胜败为 null（平局 / 单方）时不构成颠倒，留待基准补齐。
         */
        private fun detectContradictions(
            summary: BattleSummary,
            baseline: HistoricalBaseline,
        ): List<String> {
            val reasons = mutableListOf<String>()
            if (baseline.expectedWinnerSideId != null && summary.winnerSideId != null &&
                baseline.expectedWinnerSideId != summary.winnerSideId
            ) {
                val expectedName = baseline.expectedWinnerSideId
                val derivedName = summary.sideNames[summary.winnerSideId] ?: summary.winnerSideId
                reasons.add(
                    "胜败颠倒：基准胜方为「$expectedName」，推演胜方为「$derivedName」，" +
                        "终局归属与史实硬冲突",
                )
            }
            if (baseline.expectedLoserSideId != null && summary.loserSideId != null &&
                baseline.expectedLoserSideId != summary.loserSideId
            ) {
                val expectedName = baseline.expectedLoserSideId
                val derivedName = summary.sideNames[summary.loserSideId] ?: summary.loserSideId
                reasons.add(
                    "胜败颠倒：基准败方为「$expectedName」，推演败方为「$derivedName」，" +
                        "终局归属与史实硬冲突",
                )
            }
            return reasons
        }

        /**
         * 史实偏差分级记账：伤亡区间 → 城池归属 → 反复易手 → 目标达成；吻合项不出条目。
         * 偏差表按类别序数 / 目标标识 / 描述确定性排序，保证同输入两次汇总结果一致。
         */
        private fun compareWithBaseline(
            summary: BattleSummary,
            baseline: HistoricalBaseline,
        ): List<Deviation> {
            val deviations = mutableListOf<Deviation>()

            // 伤亡比对：区间内不出条目；低于下限记 MINOR；超界按倍率分 MODERATE / SEVERE。
            for (interval in baseline.casualtyIntervals) {
                val actual = summary.sideLosses[interval.sideId]
                if (actual == null) {
                    deviations.add(
                        Deviation(
                            category = DeviationCategory.CASUALTY_UNDER,
                            level = DeviationLevel.MINOR,
                            targetId = interval.sideId,
                            description = "基准阵营「${interval.sideId}」未出现在推演记录中，损耗无从核对",
                        ),
                    )
                    continue
                }
                val sideName = summary.sideNames[interval.sideId] ?: interval.sideId
                when {
                    actual < interval.minLoss -> deviations.add(
                        Deviation(
                            category = DeviationCategory.CASUALTY_UNDER,
                            level = DeviationLevel.MINOR,
                            targetId = interval.sideId,
                            description = "阵营「$sideName」损耗 $actual 低于史实下限 ${interval.minLoss}",
                        ),
                    )

                    actual > interval.maxLoss -> {
                        val ratio = actual / interval.maxLoss
                        val level = if (ratio <= CASUALTY_MODERATE_RATIO) {
                            DeviationLevel.MODERATE
                        } else {
                            DeviationLevel.SEVERE
                        }
                        deviations.add(
                            Deviation(
                                category = DeviationCategory.CASUALTY_OVER,
                                level = level,
                                targetId = interval.sideId,
                                description = "阵营「$sideName」损耗 $actual 超出史实上限 " +
                                    "${interval.maxLoss}（倍率 ${"%.2f".format(ratio)}）",
                            ),
                        )
                    }

                    // 落区间内：吻合，不出条目。
                    else -> Unit
                }
            }

            // 城池归属比对：基准城池未出现记 MINOR；终局归属与基准相反记 SEVERE。
            for ((cityId, expectedOwner) in baseline.expectedCityHoldings) {
                val actualOwner = summary.finalHoldings[cityId]
                if (actualOwner == null && cityId !in summary.finalHoldings) {
                    deviations.add(
                        Deviation(
                            category = DeviationCategory.CITY_HOLDING,
                            level = DeviationLevel.MINOR,
                            targetId = cityId,
                            description = "基准城池「$cityId」未在推演中出现，归属无从核对",
                        ),
                    )
                } else if (actualOwner != expectedOwner) {
                    deviations.add(
                        Deviation(
                            category = DeviationCategory.CITY_HOLDING,
                            level = DeviationLevel.SEVERE,
                            targetId = cityId,
                            description = "城池「$cityId」终局归属为「${actualOwner ?: "无主"}」，" +
                                "基准归属为「${expectedOwner ?: "无主"}」",
                        ),
                    )
                }
            }

            // 反复易手：同一城池相邻两次归属不同即记一条轻微偏差，供战报标注拉锯态势。
            for (cityId in summary.repeatedTradeCityIds) {
                deviations.add(
                    Deviation(
                        category = DeviationCategory.CITY_REPEAT_TRADE,
                        level = DeviationLevel.MINOR,
                        targetId = cityId,
                        description = "城池「$cityId」在本局内反复易手，归属多次拉锯",
                    ),
                )
            }

            // 目标达成比对：双方标志皆非缺位且不符，记中度偏差。
            if (baseline.expectedObjectiveAchieved != null &&
                summary.objectiveAchieved != null &&
                baseline.expectedObjectiveAchieved != summary.objectiveAchieved
            ) {
                deviations.add(
                    Deviation(
                        category = DeviationCategory.OBJECTIVE_MISMATCH,
                        level = DeviationLevel.MODERATE,
                        targetId = "objective",
                        description = "目标达成口径不符：基准 ${baseline.expectedObjectiveAchieved}，" +
                            "推演 ${summary.objectiveAchieved}",
                    ),
                )
            }

            return deviations.sortedWith(
                compareBy(
                    { it.category.ordinal },
                    { it.targetId },
                    { it.description },
                ),
            )
        }
    }
}

/**
 * 战果统计纯函数顾问（归功能侧）：规则全部收口在 [BattleOutcomeSummaryContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [DefendHoldContract]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object BattleOutcomeSummaryAdvisor : BattleOutcomeSummaryContract {

    /** 汇总门面：委托 [BattleOutcomeSummaryContract.Contract.summarize]，纯函数无附加状态。 */
    fun summarize(
        events: List<BattleOutcomeSummaryContract.TurnEvent>,
        baseline: BattleOutcomeSummaryContract.HistoricalBaseline?,
    ): BattleOutcomeSummaryContract.BattleOutcomeResult =
        BattleOutcomeSummaryContract.Contract.summarize(events, baseline)
}
