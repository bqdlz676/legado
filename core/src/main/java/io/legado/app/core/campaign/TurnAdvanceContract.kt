package io.legado.app.core.campaign

/**
 * 战役沙盘 · 回合推进与终局判定内核（W12，功能侧冻结项，纯规则收口在 core）。
 *
 * 边界口径同 [InstructionExecutionContract]：本契约只声明不可变回合快照 [TurnAdvanceSnapshot]、
 * 阵营回合记录 [SideTurnRecord]、终局类型 [EndType]、回合变更量 [TurnDelta] 与封闭推进结论
 * [TurnOutcome]；回合调度时钟、事件回放动画、势力外交归上层与视觉侧，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕落文切片：「胜利判定不是最后一回合才查——每回合都查，达到即结束」
 * （`docs/落文-原文/落文-原文-06-四渡赤水引擎.md:110`）；「duration: 30，推演回合上限」
 * （同件 :16）；断粮 / 撤离 / 溃散口径见同件 :91 / :156 / :175。切片只给胜利类型与回合上限，
 * 未给僵持累计回合数与双方同时覆没的记账口径；下列阈值与归并口径按上述战例推演，逐条写在
 * [Contract] 常量 KDoc 里，供 B 段对照战例复核。
 *
 * 〔只读复用既有契约·冻结〕阶段档复用 W04 [InstructionExecutionContract.CampaignPhase]；
 * 士气档复用既有镜像 [DefendHoldContract.MoraleGrade]。既有契约文件本单不改一字：本内核不自建
 * 阶段 / 士气第二套枚举，B 段由上层做活栈枚举映射。
 *
 * 〔终局优先级·写死·禁随机〕五类终局按下列固定顺序逐条比对，先命中先返回；不随机抽签、不按
 * 快照阵营顺序投票。同时成立的两类按括号口径取舍：
 *  1. [EndType.OBJECTIVE_MET] 目标达成：达成标志为真。与 ②全军覆没同时成立 → 取目标达成
 *     （达成是终局目的，歼灭只是手段；战果归属以达成条件记账，覆没只作达成途径写进理由）。
 *  2. [EndType.ANNIHILATED] 全军覆没：仅一方仍保有可战之兵，其余参战方全部失去作战能力。
 *     与 ③双方撤离同时成立 → 取全军覆没（战损既成事实优先于撤离姿态；被打垮一方的撤离令不改
 *     覆没定性）。
 *  3. [EndType.MUTUAL_WITHDRAWAL] 双方撤离：全部参战方均已下令撤离。与 ④超时同时成立 →
 *     取双方撤离（主动终局先于被动时限收场）。
 *  4. [EndType.TIMEOUT] 超时：回合号达到上限，前述胜负 / 撤离均未命中。与 ⑤僵持同时成立 →
 *     取超时（时限届满先于僵持累计；僵持窗口内未分胜负按超时记，不另立「僵持获胜」口径）。
 *  5. [EndType.STALEMATE] 僵持：既无胜负、亦未撤离、未到时限，而连续无进展回合数触顶；
 *     双方同时覆没（无可战之兵且未下令撤离）亦落本态，记为无胜负僵局，不归全军覆没（该类型必须
 *     有一方幸存）。
 *
 * 〔边界口径·冻结〕阶段已终局 / 回合号为负 / 回合上限非法 / 僵持回合数为负或缺位 / 达成标志缺位 /
 * 阵营表为空 / 阵营标识空白 / 兵力或补给前后值为负 / 阵营标识重复 → [TurnOutcome.Blocked]，
 * 各带中文理由；不抛异常、不猜最近阵营、不用默认「继续推进」兜底。
 */
interface TurnAdvanceContract {

    /** 终局类型封闭枚举；外部标签经上层映射，本内核只按快照字段收口判定。 */
    enum class EndType {
        /** 目标达成：战役既定作战目的已完成；胜方归属由上层按胜利条件补记。 */
        OBJECTIVE_MET,

        /** 全军覆没：一方仍有可战之兵，其余参战方全部失去作战能力。 */
        ANNIHILATED,

        /** 双方撤离：全部参战方均已下令全员脱离战场。 */
        MUTUAL_WITHDRAWAL,

        /** 超时：回合号达到上限，胜负 / 撤离口径均未命中。 */
        TIMEOUT,

        /** 僵持：连续无进展触顶，或双方同时覆没收场；无胜负方。 */
        STALEMATE,
    }

    /**
     * 单阵营回合记录：不可变纯数据；推进函数只持引用读取，前后值供变更量结算，不就地改字段。
     *
     * @param sideId 阵营标识；空白串不进判定，落 Blocked；同记录表内不得重复
     * @param sideName 阵营可读名（仅用于结论描述回源，不参与裁决）
     * @param strengthBefore 回合结算前可战规模（人 / 队计）；必须 ≥ 0
     * @param strengthAfter 回合结算后可战规模；必须 ≥ 0
     * @param moraleBefore 结算前士气档；复用 [DefendHoldContract.MoraleGrade]
     * @param moraleAfter 结算后士气档
     * @param supplyBefore 结算前存量（补给单位）；必须 ≥ 0
     * @param supplyAfter 结算后存量；必须 ≥ 0
     * @param withdrawn 本方是否已下令全员撤离；true 计入双方撤离口径
     * @param combatReady 结算后本方是否仍保有可战之兵；由上层按存活 / 兵力 / 投降位汇总后传入，
     *        本内核不二次拆解 army 表
     */
    data class SideTurnRecord(
        val sideId: String,
        val sideName: String,
        val strengthBefore: Double,
        val strengthAfter: Double,
        val moraleBefore: DefendHoldContract.MoraleGrade,
        val moraleAfter: DefendHoldContract.MoraleGrade,
        val supplyBefore: Double,
        val supplyAfter: Double,
        val withdrawn: Boolean,
        val combatReady: Boolean,
    )

    /**
     * 回合快照：不可变。
     *
     * @param phase 当前阶段；[InstructionExecutionContract.CampaignPhase.FINISHED] 时不再推进
     * @param turn 当前回合号；必须 ≥ 0，与 [duration] 比对判超时
     * @param duration 推演回合上限（回合数）；必须 ≥ 1
     * @param objectiveAchieved 既定目标是否已达成；null = 达成标志缺位，落 Blocked，不补默认未达成
     * @param stalemateTurns 连续无进展回合数；null = 计数缺位，落 Blocked；必须 ≥ 0
     * @param sides 参战阵营回合记录表；空表落 Blocked，不按「单方无事」兜底
     */
    data class TurnAdvanceSnapshot(
        val phase: InstructionExecutionContract.CampaignPhase,
        val turn: Int,
        val duration: Int,
        val objectiveAchieved: Boolean?,
        val stalemateTurns: Int?,
        val sides: List<SideTurnRecord>,
    )

    /**
     * 本回合已发生的变更量：士气 / 兵力 / 补给各一项，继续推进与终局结论均随附，禁止空转。
     *
     * @param morale 士气变更量（0~1 归一化，正 = 上升，负 = 下降）；按各阵营档位序数差取均值
     * @param strength 兵力变更量（各阵营 after-before 之和；负 = 本回合折损）
     * @param supply 补给变更量（各阵营 after-before 之和；负 = 本回合消耗）
     */
    data class TurnDelta(
        val morale: Double,
        val strength: Double,
        val supply: Double,
    )

    /** 回合推进封闭结论：继续 / 终局 / 阻断，三态互斥，禁 null 兜底。 */
    sealed interface TurnOutcome {

        /**
         * 继续推进：未命中任一终局口径；[nextTurn] 为下一回合号，[delta] 为本回合变更量。
         *
         * @param nextTurn 下一回合号（= 快照回合号 + 1）
         * @param delta 本回合士气 / 兵力 / 补给变更量
         * @param note 可读推进说明（中文短句，可直接进事件日志）
         */
        data class Continuing(
            val nextTurn: Int,
            val delta: TurnDelta,
            val note: String,
        ) : TurnOutcome

        /**
         * 终局：命中五类终局之一；[type] 为固定优先级收口的类型，[reason] 写明判定依据。
         *
         * @param type 终局类型（优先级见接口 KDoc ①~⑤）
         * @param winnerSideId 胜方阵营标识；无胜负方（撤离 / 僵持 / 双方覆没）为 null
         * @param loserSideId 败方阵营标识；无明确败方为 null
         * @param delta 本回合变更量（终局当日同样记账，不缺项）
         * @param reason 判定依据（中文短句，可直接展示）
         */
        data class Ended(
            val type: EndType,
            val winnerSideId: String?,
            val loserSideId: String?,
            val delta: TurnDelta,
            val reason: String,
        ) : TurnOutcome

        /**
         * 阻断：快照缺字段 / 字段越界 / 阶段冲突；上层必须走待补数据 / 重判分支，
         * 不得把本态解释为「继续推进」或「已终局」。
         */
        data class Blocked(val reason: String) : TurnOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 连续僵持回合门槛：[TurnAdvanceSnapshot.stalemateTurns] 达到本值且无其他终局命中，
         * 落 [EndType.STALEMATE]。
         *
         * 依据：切片只给回合上限 30（落文-原文-06:16），未给僵持累计回合数；按上限的 1/5 推演
         * 取 6 回合，量级对齐既有守备时限 [DefendHoldContract.Contract.MAX_HOLD_DAYS] 与断粮
         * 3 回合窗口（SupplyLineContract），B 段对照战例复核。
         */
        const val STALEMATE_TURNS_THRESHOLD: Int = 6

        /**
         * 士气档归一化分母：[DefendHoldContract.MoraleGrade] 序数区间 0..3，档序数差除以本值
         * 落到 0~1 变更量；档位条目增减时本常量须同步复核。
         */
        const val MORALE_DELTA_DENOMINATOR: Double = 3.0

        /**
         * 纯函数推进：回合快照 → 封闭结论。
         *
         * 校验顺序：阶段闸门 → 回合号 / 上限 / 僵持计数 / 达成标志闸门 → 阵营表与逐阵营字段闸门 →
         * 按固定优先级 ①~⑤ 逐条比对终局口径；任一前置边界命中即返回对应封闭态，不继续改下游字段。
         * 本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun advance(snapshot: TurnAdvanceSnapshot): TurnOutcome {
            val blocked = validate(snapshot)
            if (blocked != null) return TurnOutcome.Blocked(blocked)

            val objectiveAchieved = snapshot.objectiveAchieved!!
            val stalemateTurns = snapshot.stalemateTurns!!
            val sides = snapshot.sides
            val delta = computeDelta(sides)
            val readySides = sides.filter { it.combatReady }

            // 优先级①：目标达成。达成是终局目的，先于战损 / 撤离 / 时限记账；
            // 即便同时命中覆没口径，战果归属仍按达成条件记，覆没途径写进理由。
            if (objectiveAchieved) {
                return TurnOutcome.Ended(
                    type = EndType.OBJECTIVE_MET,
                    winnerSideId = null,
                    loserSideId = null,
                    delta = delta,
                    reason = "既定作战目标已达成，战役以目标达成收场",
                )
            }

            // 优先级②：全军覆没。多方会战时恰一方可战；单边会战唯一一方失去作战能力亦按覆没记。
            // 与撤离口径同时成立时优先本态：战损既成事实，撤离令不改覆没定性。
            if (readySides.size == 1 && sides.size >= 2) {
                val winner = readySides[0]
                val loser = sides.first { it.sideId != winner.sideId }
                return TurnOutcome.Ended(
                    type = EndType.ANNIHILATED,
                    winnerSideId = winner.sideId,
                    loserSideId = loser.sideId,
                    delta = delta,
                    reason = "${loser.sideName} 全军覆没，${winner.sideName} 仍保有可战之兵",
                )
            }
            if (sides.size == 1 && readySides.isEmpty()) {
                val lone = sides[0]
                return TurnOutcome.Ended(
                    type = EndType.ANNIHILATED,
                    winnerSideId = null,
                    loserSideId = lone.sideId,
                    delta = delta,
                    reason = "${lone.sideName} 全军覆没，场上无幸存可战之兵",
                )
            }

            // 优先级③：双方撤离。全部参战方均已下令撤离；主动终局先于被动时限收场。
            if (sides.all { it.withdrawn }) {
                return TurnOutcome.Ended(
                    type = EndType.MUTUAL_WITHDRAWAL,
                    winnerSideId = null,
                    loserSideId = null,
                    delta = delta,
                    reason = "全部参战方均已下令撤离，战役双方撤离收场",
                )
            }

            // 优先级④：超时。回合号达到上限；与僵持口径同时成立时优先本态，不记僵持获胜。
            if (snapshot.turn >= snapshot.duration) {
                return TurnOutcome.Ended(
                    type = EndType.TIMEOUT,
                    winnerSideId = null,
                    loserSideId = null,
                    delta = delta,
                    reason = "回合数达到上限 ${snapshot.duration}，胜负未分，超时收场",
                )
            }

            // 优先级⑤：僵持。双方同时覆没（无可战之兵且未撤离）按无胜负僵局记；
            // 其余为连续无进展回合数触顶。本态不归全军覆没：覆没必须有一方幸存。
            if (readySides.isEmpty()) {
                return TurnOutcome.Ended(
                    type = EndType.STALEMATE,
                    winnerSideId = null,
                    loserSideId = null,
                    delta = delta,
                    reason = "双方同时覆没，均无可战之兵，无胜负僵局收场",
                )
            }
            if (stalemateTurns >= STALEMATE_TURNS_THRESHOLD) {
                return TurnOutcome.Ended(
                    type = EndType.STALEMATE,
                    winnerSideId = null,
                    loserSideId = null,
                    delta = delta,
                    reason = "连续 $stalemateTurns 回合无进展，触僵持门槛 $STALEMATE_TURNS_THRESHOLD，僵局收场",
                )
            }

            return TurnOutcome.Continuing(
                nextTurn = snapshot.turn + 1,
                delta = delta,
                note = "本回合结算完毕，态势未命中任一终局口径，推进至第 ${snapshot.turn + 1} 回合",
            )
        }

        /**
         * 快照合法性闸门：返回中文理由字符串即阻断；返回 null 表示字段齐备可进终局比对。
         * 校验只认快照原值，不补默认值、不猜缺失阵营。
         */
        private fun validate(snapshot: TurnAdvanceSnapshot): String? {
            if (snapshot.phase != InstructionExecutionContract.CampaignPhase.ONGOING) {
                return "战役已终局（阶段 ${snapshot.phase}），不再推进回合"
            }
            if (snapshot.turn < 0) {
                return "回合号为负（${snapshot.turn}），快照数据异常"
            }
            if (snapshot.duration < 1) {
                return "回合上限非法（${snapshot.duration}），快照数据异常"
            }
            if (snapshot.objectiveAchieved == null) {
                return "缺目标达成标志，无法判定目标达成终局"
            }
            if (snapshot.stalemateTurns == null) {
                return "缺僵持回合数（连续无进展计数），无法判定僵持终局"
            }
            if (snapshot.stalemateTurns < 0) {
                return "僵持回合数为负（${snapshot.stalemateTurns}），快照数据异常"
            }
            if (snapshot.sides.isEmpty()) {
                return "参战阵营军队列表为空，无法推进回合"
            }

            val seenIds = mutableSetOf<String>()
            for (side in snapshot.sides) {
                val sideId = side.sideId.trim()
                if (sideId.isEmpty()) {
                    return "阵营标识为空，回合记录无法归属"
                }
                if (!seenIds.add(sideId)) {
                    return "阵营标识「$sideId」重复登记，快照数据异常"
                }
                if (side.strengthBefore < 0.0 || side.strengthAfter < 0.0) {
                    return "阵营「${side.sideName}」兵力为负（前 ${side.strengthBefore} / 后 ${side.strengthAfter}），数据异常"
                }
                if (side.supplyBefore < 0.0 || side.supplyAfter < 0.0) {
                    return "阵营「${side.sideName}」补给为负（前 ${side.supplyBefore} / 后 ${side.supplyAfter}），数据异常"
                }
            }
            return null
        }

        /**
         * 汇总本回合变更量：兵力 / 补给按各阵营 after-before 求和；士气按档位序数差归一化后取均值，
         * 正号表示上升、负号表示下降（序数越大士气越低，故差值取 before-after）。
         */
        private fun computeDelta(sides: List<SideTurnRecord>): TurnDelta {
            val strength = sides.sumOf { it.strengthAfter - it.strengthBefore }
            val supply = sides.sumOf { it.supplyAfter - it.supplyBefore }
            val morale = if (sides.isEmpty()) {
                0.0
            } else {
                sides.sumOf {
                    (it.moraleBefore.ordinal - it.moraleAfter.ordinal) / MORALE_DELTA_DENOMINATOR
                } / sides.size
            }
            return TurnDelta(morale = morale, strength = strength, supply = supply)
        }
    }
}

/**
 * 回合推进判定纯函数顾问（归功能侧）：规则全部收口在 [TurnAdvanceContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [DefendHoldContract]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object TurnAdvanceAdvisor : TurnAdvanceContract {

    /** 推进门面：委托 [TurnAdvanceContract.Contract.advance]，纯函数无附加状态。 */
    fun advance(
        snapshot: TurnAdvanceContract.TurnAdvanceSnapshot,
    ): TurnAdvanceContract.TurnOutcome =
        TurnAdvanceContract.Contract.advance(snapshot)
}
