package io.legado.app.core.campaign

/**
 * 战役沙盘 · 多路补给队列派发调度内核（纯规则收口在 core，功能侧冻结项）。
 *
 * 边界口径同 [SupplyLineContract] / [MarchRouteContract]：本契约只声明不可变补给申请快照
 * [SupplyRequest]、派发计划 [DispatchPlan]、推迟记录 [DeferredRequest] 与封闭调度结论
 * [DispatchOutcome]；回合时钟、运力台账、事件日志与地图渲染归上层与视觉侧，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔职责边界·冻结〕W11 [SupplyLineContract] 回答「这一路还能撑几天、断粮后果多重」；
 * 本契约回答「本回合有限运力先派哪几路、每路运多少、哪几路推迟、缺口多少」。本内核不重复
 * 建存量 / 消耗账本，断粮倒计时由上层按 W11 剩余天数喂入；粮道是否已被切断归 W11 `Cut`
 * 口径，本内核不二次判定断线。
 *
 * 〔调度优先级·写死〕数据闸门 → 重复申请合并 → 运力为 0 硬分支 → 按急需度排序（断粮倒计时
 * 升序 → 路程折算送达日数升序 → 缺额降序）→ 运力上限内贪心派发；先命中先返回，不随机抽签、
 * 不按申请顺序投票。运力竞争时先救断粮最近者（同 W11 断线 / 断粮属硬生存条件、先于路况丰歉
 * 记账的口径）。
 *
 * 〔边界口径·冻结〕空队列 → [DispatchOutcome.NoDemand]；运力为负 / 运量为负 / 倒计时为负 /
 * 路程为负 / 地形系数越界 / 标识空白 → [DispatchOutcome.InsufficientData]；运力为 0 且队列非空
 * → [DispatchOutcome.Overstretched]（缺口 = 全部申请缺额）；运力不足 → [DispatchOutcome.Overstretched]，
 * 必须回传缺口量；不抛异常、不猜最近申请路、不用默认「全部派出」兜底。
 */
interface SupplyDispatchContract {

    /**
     * 一路补给申请快照：不可变纯数据；调度函数只持引用读取，不就地改任何字段。
     *
     * @param armyId 目标军队标识；空白串不进调度，落 InsufficientData
     * @param armyName 军队可读名（仅用于结论描述回源，不参与裁决）
     * @param deficitUnits 本回合缺额（补给单位）；必须 ≥ 0，0 为「无缺额」推迟分支，负值落数据不足
     * @param daysToStarvation 断粮倒计时（日，对齐 W11 剩余天数口径）；必须 ≥ 0，负值落数据不足
     * @param routeLength 申请路程（里 / 公里计）；必须 ≥ 0，负值落数据不足
     * @param terrainFactor 途经地形系数（与运力 / 速度相乘的单因子，基准 1.00 = 平坦官道）；
     *        合法区间 (0.0, 1.0]，与 W11 / W34 系数口径一致
     */
    data class SupplyRequest(
        val armyId: String,
        val armyName: String,
        val deficitUnits: Double,
        val daysToStarvation: Double,
        val routeLength: Double,
        val terrainFactor: Double,
    )

    /**
     * 已批准派发的一路计划：不可变结果数据。
     *
     * @param armyId 目标军队标识（回源核对用）
     * @param allocatedUnits 本回合实派运量（补给单位）；≤ 申请缺额，≤ 剩余运力
     * @param projectedTransitDays 路程折算后预计送达日数（= 路程 / 基准粮队日行 × 地形系数）
     * @param urgencyScore 急需度分值（越大越急）；仅作排序结果回传与复核，裁决顺序见 [Contract] 比较器
     * @param reason 派发理由（中文短句，可直接展示）
     */
    data class DispatchPlan(
        val armyId: String,
        val allocatedUnits: Double,
        val projectedTransitDays: Double,
        val urgencyScore: Double,
        val reason: String,
    )

    /**
     * 被推迟的一路：显式记录缺额与理由，不静默丢弃、不并入缺口布尔空壳。
     *
     * @param armyId 目标军队标识
     * @param deficitUnits 未获派发的申请缺额（补给单位）
     * @param reason 推迟理由（中文短句，可直接展示）
     */
    data class DeferredRequest(
        val armyId: String,
        val deficitUnits: Double,
        val reason: String,
    )

    /** 调度封闭结论：已派发 / 运力透支 / 无需求 / 数据不足，四态互斥，禁 null 兜底。 */
    sealed interface DispatchOutcome {

        /**
         * 本回合派发完成：获批计划落 [plans]，非运力原因推迟的路数落 [deferred]（带理由）；
         * 本态下缺口量为 0，未满足需求只可能来自「无缺额」等非竞争推迟分支。
         *
         * @param plans 获批派发计划（按急需度降急序排列）
         * @param deferred 推迟记录（带中文理由）
         * @param reason 本回合调度结论理由
         */
        data class Dispatched(
            val plans: List<DispatchPlan>,
            val deferred: List<DeferredRequest>,
            val reason: String,
        ) : DispatchOutcome

        /**
         * 运力透支：本回合可用运力不足以覆盖获批 / 未获批需求，必须回传缺口量 [shortfall]；
         * [plans] 为运力耗尽前已挤出的派发计划（含部分派发），未获派发的路数不单列，
         * 其缺额计入 [shortfall]。
         *
         * @param plans 已挤出的派发计划（按急需度降急序排列）
         * @param shortfall 缺口量（补给单位）= Σ 申请缺额 - Σ 实派运量，≥ 0
         * @param reason 透支理由（中文短句；缺口超上报上限时在理由中显式标注）
         */
        data class Overstretched(
            val plans: List<DispatchPlan>,
            val shortfall: Double,
            val reason: String,
        ) : DispatchOutcome

        /** 无需求：申请队列为空，本回合不派发任何一路；上层不得据此渲染空态卡片，只回推进度。 */
        data object NoDemand : DispatchOutcome

        /**
         * 数据不足：快照缺字段 / 字段为负 / 系数越界 / 标识空白；上层必须走待补数据 / 重判分支，
         * 不得把本态解释为「运力充足」或「全部推迟」。
         */
        data class InsufficientData(val reason: String) : DispatchOutcome
    }

    /** 调度规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 地形系数合法下界（开区间）：≤ 0 意味着路不通 / 补给不可达，应走数据异常口径而非补正。 */
        const val TERRAIN_FACTOR_MIN: Double = 0.0

        /** 地形系数合法上界（闭区间）：> 1.0 等于运力加成，不在本内核口径内，判越界。 */
        const val TERRAIN_FACTOR_MAX: Double = 1.0

        /**
         * 基准粮队日行速度（里 / 日，未乘地形系数）。
         *
         * 推演依据：切片只给「行军速度 = 基础速度 × 路况系数 × 疲劳惩罚」方向
         * （`docs/落文-原文/落文-原文-06-四渡赤水引擎.md:80`），未给辎重粮队日行档；
         * 按古代粮队日行约 20 里推演，B 段对照战例复核。折算送达日数 = 路程 /（基准速度 × 地形系数）。
         */
        const val BASE_CARAVAN_SPEED: Double = 20.0

        /**
         * 单回合缺口上报上限（补给单位）：缺口超过本值时，[DispatchOutcome.Overstretched] 理由
         * 显式标注「超出上报上限」，提示上层需追加后方运力或就地征集；本内核不自行削减缺口数字。
         *
         * 推演依据：规格未给单回合征集 / 转运上限；取 500.0 为推演档位，B 段结合规模单位口径复核。
         */
        const val SHORTFALL_REPORT_MAX: Double = 500.0

        /** 急需度分值防除零 ε：倒计时为 0（已断粮）时分母不落 0，常量集中不散落魔法数。 */
        const val SCORE_EPSILON: Double = 1e-9

        /** 路程折算送达日数在急需度分值中的折减权重：同倒计时下越远的路分值越低。 */
        const val ROUTE_PENALTY_WEIGHT: Double = 0.1

        /**
         * 纯函数调度：补给申请队列 + 本回合总运力 → 封闭结论。
         *
         * 校验顺序：运力负值闸门 → 空队列 → 逐路字段闸门 → 同目标重复申请合并 → 运力为 0 硬分支 →
         * 急需度排序 → 运力上限内贪心派发；任一前置边界命中即返回对应封闭态，不继续改下游字段。
         * 本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun dispatch(requests: List<SupplyRequest>, totalCapacity: Double): DispatchOutcome {
            if (totalCapacity < 0.0) {
                return DispatchOutcome.InsufficientData(
                    "本回合运力为负（$totalCapacity），数据异常",
                )
            }
            if (requests.isEmpty()) {
                return DispatchOutcome.NoDemand
            }

            val dataIssue = validate(requests)
            if (dataIssue != null) {
                return DispatchOutcome.InsufficientData(dataIssue)
            }

            val merged = mergeDuplicates(requests)

            // 运力为 0 硬分支：队列非空但无车可派，全部缺额计入缺口，不落「全部推迟」布尔空壳。
            if (totalCapacity == 0.0) {
                val totalDemand = merged.sumOf { it.request.deficitUnits }
                return DispatchOutcome.Overstretched(
                    plans = emptyList(),
                    shortfall = totalDemand,
                    reason = "本回合运力为 0，${merged.size} 路申请全部无法派出，缺口 $totalDemand 补给单位",
                )
            }

            val ordered = merged.sortedWith(
                compareBy(
                    { it.request.daysToStarvation },
                    { transitDays(it.request) },
                    { -it.request.deficitUnits },
                ),
            )

            var remaining = totalCapacity
            val plans = mutableListOf<DispatchPlan>()
            val deferred = mutableListOf<DeferredRequest>()
            var shortfall = 0.0

            for (entry in ordered) {
                val req = entry.request
                val transit = transitDays(req)

                // 无缺额分支：不占运力，显式推迟并记理由，不混入运力竞争排序结果。
                if (req.deficitUnits <= 0.0) {
                    deferred.add(
                        DeferredRequest(
                            armyId = req.armyId,
                            deficitUnits = 0.0,
                            reason = "本回合无缺额，无需派发，不占用运力",
                        ),
                    )
                    continue
                }

                val allocated = minOf(req.deficitUnits, remaining)
                if (allocated <= 0.0) {
                    deferred.add(
                        DeferredRequest(
                            armyId = req.armyId,
                            deficitUnits = req.deficitUnits,
                            reason = "本回合运力已尽，该路整体推迟，排入下回合优先队列",
                        ),
                    )
                    shortfall += req.deficitUnits
                    continue
                }

                remaining -= allocated
                val remainder = req.deficitUnits - allocated
                if (remainder > 0.0) {
                    shortfall += remainder
                }

                val mergeNote = if (entry.sourceCount > 1) {
                    "；同目标 ${entry.sourceCount} 路申请已合并"
                } else {
                    ""
                }
                plans.add(
                    DispatchPlan(
                        armyId = req.armyId,
                        allocatedUnits = allocated,
                        projectedTransitDays = transit,
                        urgencyScore = urgencyScore(req),
                        reason = "按急需度获批 $allocated 补给单位，预计 ${transit} 日送达$mergeNote",
                    ),
                )
            }

            if (shortfall > 0.0) {
                val overLimit = shortfall > SHORTFALL_REPORT_MAX
                val reason = if (overLimit) {
                    "运力不足：缺口 $shortfall 补给单位，超出单回合上报上限 $SHORTFALL_REPORT_MAX，" +
                        "需后方追加运力或就地征集"
                } else {
                    "运力不足：缺口 $shortfall 补给单位，未获批路数排入下回合优先队列"
                }
                return DispatchOutcome.Overstretched(
                    plans = plans.toList(),
                    shortfall = shortfall,
                    reason = reason,
                )
            }

            return DispatchOutcome.Dispatched(
                plans = plans.toList(),
                deferred = deferred.toList(),
                reason = "本回合运力覆盖全部获批申请，推迟 ${deferred.size} 路无缺额申请",
            )
        }

        /**
         * 快照合法性闸门：返回中文理由字符串即数据不足；返回 null 表示字段齐备可进调度比对。
         * 校验只认快照原值，不补默认值、不猜缺额。
         */
        private fun validate(requests: List<SupplyRequest>): String? {
            for (req in requests) {
                if (req.armyId.isBlank()) {
                    return "军队标识为空，补给申请无法归属"
                }
                if (req.deficitUnits < 0.0) {
                    return "申请「${req.armyName}」运量为负（${req.deficitUnits}），数据异常"
                }
                if (req.daysToStarvation < 0.0) {
                    return "申请「${req.armyName}」断粮倒计时为负（${req.daysToStarvation}），数据异常"
                }
                if (req.routeLength < 0.0) {
                    return "申请「${req.armyName}」路程为负（${req.routeLength}），数据异常"
                }
                if (req.terrainFactor <= TERRAIN_FACTOR_MIN || req.terrainFactor > TERRAIN_FACTOR_MAX) {
                    return "申请「${req.armyName}」地形系数越出 (0,1]（${req.terrainFactor}），数据异常"
                }
            }
            return null
        }

        /** 合并条目：归并后的申请快照 + 来源路数（理由回传用，> 1 即发生过重复申请合并）。 */
        private data class MergedEntry(val request: SupplyRequest, val sourceCount: Int)

        /**
         * 同目标重复申请合并：同一 [SupplyRequest.armyId] 的多路申请归并为一路——缺额求和、
         * 倒计时取最小（最急口径）、路程取最短、地形系数取最低（最保守折算）；合并只发生在
         * 字段闸门通过之后，不在数据不足态上做归并猜测。
         */
        private fun mergeDuplicates(requests: List<SupplyRequest>): List<MergedEntry> =
            requests.groupBy { it.armyId }.map { (armyId, group) ->
                val first = group.first()
                val merged = SupplyRequest(
                    armyId = armyId,
                    armyName = first.armyName,
                    deficitUnits = group.sumOf { it.deficitUnits },
                    daysToStarvation = group.minOf { it.daysToStarvation },
                    routeLength = group.minOf { it.routeLength },
                    terrainFactor = group.minOf { it.terrainFactor },
                )
                MergedEntry(merged, group.size)
            }

        /** 路程折算送达日数：路程 /（基准粮队日行 × 地形系数）；系数越小路越难走，送达越慢。 */
        private fun transitDays(req: SupplyRequest): Double =
            req.routeLength / (BASE_CARAVAN_SPEED * req.terrainFactor)

        /** 急需度分值：倒计时越短分值越高，同倒计时下路程折算越远折减越多；仅回传复核用。 */
        private fun urgencyScore(req: SupplyRequest): Double =
            1.0 / (req.daysToStarvation + SCORE_EPSILON) -
                transitDays(req) * ROUTE_PENALTY_WEIGHT
    }
}

/**
 * 多路补给调度纯函数顾问（归功能侧）：规则全部收口在 [SupplyDispatchContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [SupplyLineContract] / [MarchRouteContract]：实现体内一律用全限定
 * 嵌套类型，不裸写嵌套类型、不用 typealias 绕行。
 */
object SupplyDispatchAdvisor : SupplyDispatchContract {

    /** 调度门面：委托 [SupplyDispatchContract.Contract.dispatch]，纯函数无附加状态。 */
    fun dispatch(
        requests: List<SupplyDispatchContract.SupplyRequest>,
        totalCapacity: Double,
    ): SupplyDispatchContract.DispatchOutcome =
        SupplyDispatchContract.Contract.dispatch(requests, totalCapacity)
}
