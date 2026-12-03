package io.legado.app.core.campaign

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * 战役沙盘 · 围点打援节奏决策内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本件定位〕给定攻城方兵力、城防耐久、守方援军兵力与到达日数，推演「先破城 vs 先打援」：
 * 算破城所需日数区间，与援军到达日比较，给出急攻 / 分兵阻援 / 全师打援 / 弃围四类建议；
 * 含围三阙一（留缺口诱敌）时的留守分配比例与缺口兵力下限；粮道可断则守方耐久加速衰减。
 * 只出不可变快照与封闭结论，不持有运行时状态、不读时钟、不抛运行时异常。
 *
 * 〔与既有切片的分工·冻结〕
 * - W94 多方合兵 [CoalitionMarchContract]：编排多支部队向同一合兵点机动、择主帅与并进队列；
 *   本件不算合兵点、不排队列，只消费各方给定的兵力与到达日数做攻城节奏判断。
 * - W73 对位裁决 [DuelAdjudicationContract]：两名武将单次交手的分项胜负与胜率区间；
 *   本件不裁决单挑胜负、不算武将优势差，只在战役层面判断「破城与打援谁先谁后」。
 * - 沙盘动画、箭头推进、兵力配色、镜头联动归上层视觉侧；core 零 `android.*` /
 *   `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔破城日数模型·推演口径待 B 段复核〕规格未给逐日攻城削耐久公式，本件取
 * 「耐久 ÷（攻城兵力 × 单兵单日削耐久率）」为点估，再向两侧扩 [Contract.DAY_HALF_WIDTH]
 * 日得闭区间；粮道断时耐久按 [Contract.CUT_OFF_DECAY_MULTIPLIER] 折算加速衰减。
 * 全部阈值集中在 [Contract]，B 段对照战役战例复核档位，core 内不散落魔法数。
 *
 * 〔结论优先级·写死〕数据闸门 → 缺口兵力下限 → 持久力不可支（旷日 / 众寡悬殊）→
 * 破城先于援军 → 临界窗口 → 援军先至（分兵 / 全师）；前置边界命中即返回对应封闭态，
 * 不改下游字段。
 *
 * 〔边界口径·冻结〕攻城兵力 ≤ 0、城防耐久 ≤ 0、援军兵力 ≤ 0、援军到达日数 ≤ 0、
 * 粮道状态未知、缺口兵力低于下限 → 对应 [SiegeOutcome.InsufficientData] 或
 * [SiegeOutcome.Unviable]，各带中文理由；不抛异常、不补默认值、不猜破城日数、不出空白态。
 */
interface SiegeReliefContract {

    /** 粮道封闭三态：已断 / 完好 / 未知；未知按显式边界拒绝，不按「完好」兜底。 */
    enum class GrainLineStatus {
        /** 粮道已断：守方补给不继，耐久加速衰减，破城日数缩短。 */
        CUT_OFF,

        /** 粮道完好：守方补给如常，耐久按常规口径衰减。 */
        INTACT,

        /** 状态未知：情报缺失，交上层补探子回报，不猜粮道好坏。 */
        UNKNOWN,
    }

    /** 围点打援四类建议：急攻 / 分兵阻援 / 全师打援 / 弃围；与四态结论一一对应取用。 */
    enum class SiegePlan {
        /** 趁援未至急攻：破城日数上限明显早于援军到达，一鼓下城。 */
        STORM_BEFORE_RELIEF,

        /** 分兵阻援：攻城方兵力可分出一部扼援道，主力继续围城，迟滞援军待城破。 */
        DETACH_BLOCK,

        /** 全师打援：围城不足以下城，主力撤围集中先歼援军，再图回围。 */
        FULL_FORCE_RELIEF,

        /** 弃围：持久力不可支或众寡悬殊，不宜继续顿兵坚城之下。 */
        ABANDON_SIEGE,
    }

    /**
     * 破城日数闭区间（不可变）；[lowerDays] 为乐观下限，[upperDays] 为保守上限，
     * 两端均按整日取整，下限夹回 ≥ 1，不允许出现「当日破城」的零日口径。
     */
    data class BreakDaysInterval(
        val lowerDays: Int,
        val upperDays: Int,
    )

    /**
     * 围三阙一兵力分配快照（不可变）；[recommendedGarrison] 为建议留守缺口兵力，
     * [minimumGarrison] 为缺口兵力下限（低于此数诱敌不成反被突破），
     * [assaultStrength] 为抽走缺口守军后仍可投入攻城的兵力。
     * 未留缺口时三项依次为 0 / 0 / 攻城全兵力，属确定性零值，非缺数据 null 兜底。
     */
    data class GapAllocation(
        val recommendedGarrison: Double,
        val minimumGarrison: Double,
        val assaultStrength: Double,
    )

    /**
     * 围点打援请求快照（不可变纯数据）；空白标识落 InsufficientData，不补默认值。
     * @param siegeArmyId 攻城方部队标识；空白串落数据不足
     * @param siegeArmyName 可读名（仅结论描述回源，不参与算账）
     * @param siegeStrength 攻城方可战兵力；必须 > [Contract.MIN_STRENGTH]
     * @param wallDurability 城防耐久；必须 > [Contract.MIN_STRENGTH]，≤ 0 为显式边界分支
     * @param reliefArmyId 援军部队标识；空白串落数据不足
     * @param reliefStrength 援军可战兵力；必须 > [Contract.MIN_STRENGTH]
     * @param reliefArrivalDays 援军到达日数；必须 ≥ [Contract.MIN_DAYS]，≤ 0 为显式边界分支
     * @param grainLine 粮道状态；[GrainLineStatus.UNKNOWN] 落数据不足
     * @param leaveGap 是否围三阙一留缺口诱敌；true 时校验缺口兵力下限
     * @param gapGarrisonStrength 缺口驻防兵力；留缺口时必须 ≥ [Contract.GAP_MIN_RATIO] × 攻城兵力
     */
    data class SiegeRequest(
        val siegeArmyId: String,
        val siegeArmyName: String,
        val siegeStrength: Double,
        val wallDurability: Double,
        val reliefArmyId: String,
        val reliefStrength: Double,
        val reliefArrivalDays: Int,
        val grainLine: GrainLineStatus,
        val leaveGap: Boolean,
        val gapGarrisonStrength: Double,
    )

    /**
     * 围点打援封闭结论：已定建议 / 临界窗口 / 不可行（弃围）/ 数据不足，四态互斥，
     * 禁 null 兜底；上层按 sealed 分支逐态接战，不得把 InsufficientData 解释为「可继续围」。
     */
    sealed interface SiegeOutcome {

        /**
         * 已定建议：[plan] 为四类建议之一；[days] 为破城日数区间；
         * [allocation] 为围三阙一兵力分配快照；[reasons] 逐条写明依据与口径。
         */
        data class Advised(
            val plan: SiegePlan,
            val days: BreakDaysInterval,
            val allocation: GapAllocation,
            val reasons: List<String>,
        ) : SiegeOutcome

        /**
         * 临界窗口：破城与援军到达日数落在临界带宽内，先后难料；[plan] 取分兵阻援为
         * 稳妥取向；[gapDays] 为援军到达日距破城下限的日数差（负号表示援军可能先至）；
         * [reason] 写明临界依据。
         */
        data class Margin(
            val plan: SiegePlan,
            val gapDays: Int,
            val allocation: GapAllocation,
            val reason: String,
        ) : SiegeOutcome

        /** 不可行：缺口兵力不足 / 旷日持久 / 众寡悬殊；上层改道或补兵，不得按围城续算。 */
        data class Unviable(val reason: String) : SiegeOutcome

        /** 数据不足：非法 / 缺位输入；上层走待补数据分支，不得解释为「战况平稳可围」。 */
        data class InsufficientData(val reason: String) : SiegeOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 兵力 / 耐久合法下界（开区间）：≤ 本值即数据异常；零兵零城不进决策。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 日数合法下界（闭区间）：≤ 0 即数据异常，不按「当日抵达 / 当日破城」兜底。 */
        const val MIN_DAYS: Int = 1

        /**
         * 单兵单日削耐久率：攻城点估日数 = 耐久 ÷（攻城兵力 × 本值）。
         * 推演取 0.5（每兵每日削 0.5 点耐久），规格未给逐日公式，B 段复核。
         */
        const val SIEGE_RATE_PER_SOLDIER: Double = 0.5

        /**
         * 破城日数区间半宽：点估向两侧各扩本值得闭区间；原著口径不确定，不给单日定值。
         * 推演取 1.0 日，B 段复核。
         */
        const val DAY_HALF_WIDTH: Double = 1.0

        /**
         * 粮道断折耐久系数：守方粮道断绝后，耐久按本值折算（< 1 即加速衰减），
         * 破城日数相应缩短。推演取 0.75（折损两成五），B 段复核。
         */
        const val CUT_OFF_DECAY_MULTIPLIER: Double = 0.75

        /**
         * 临界带宽：破城区间端点与援军到达日差 ≤ 本值即判临界，先后难料。
         * 推演取 1 日，与区间半宽同量级，B 段复核。
         */
        const val CRITICAL_MARGIN_DAYS: Int = 1

        /**
         * 阙一留守比例：建议缺口驻防兵力 = 攻城兵力 × 本值；留缺口诱敌但不抽走过多
         * 攻城兵力。推演取 0.25（两成五），B 段复核。
         */
        const val GAP_GARRISON_RATIO: Double = 0.25

        /**
         * 缺口兵力下限比例：缺口驻防兵力不得低于攻城兵力 × 本值，低于即诱敌不成、
         * 缺口反被突破，落 Unviable。推演取 0.15（一成五），B 段复核。
         */
        const val GAP_MIN_RATIO: Double = 0.15

        /**
         * 分兵阻援兵力门槛：攻城兵力 ≥ 援军兵力 × 本值才可分一部扼援道；
         * 达不到则围城与阻援两头落空，取全师打援。推演取 1.2，B 段复核。
         */
        const val DETACH_OUTNUMBER_RATIO: Double = 1.2

        /**
         * 众寡悬殊比：援军兵力 > 攻城兵力 × 本值即判不可行，不宜顿兵城下待援。
         * 推演取 1.8，B 段复核。
         */
        const val RELIEF_OVERWHELM_RATIO: Double = 1.8

        /**
         * 旷日上限：破城日数上限 > 本值即师老兵疲，落弃围；规格未给围城时限，
         * 推演取 30 日，B 段复核。
         */
        const val MAX_SIEGE_DAYS: Int = 30

        /**
         * 纯函数决策：请求快照 → 四态封闭结论。
         * 校验顺序：标识空白 → 兵力 / 耐久 / 日数闸门 → 粮道未知 → 缺口兵力下限 →
         * 持久力不可支 → 破城先于援军 → 临界窗口 → 援军先至分流。
         * 本函数纯：不读时钟 / 平台状态，不抛异常。
         */
        fun judge(request: SiegeRequest): SiegeOutcome {
            // 闸门①：双方标识空白。空白记录无法归属，不按匿名部队兜底。
            if (request.siegeArmyId.isBlank()) {
                return SiegeOutcome.InsufficientData("攻城方部队标识空白，围点记录无法归属")
            }
            if (request.reliefArmyId.isBlank()) {
                return SiegeOutcome.InsufficientData("援军部队标识空白，打援记录无法归属")
            }
            // 闸门②：兵力 / 耐久 / 日数越界。≤ 0 均为显式边界分支，不按满值或当日兜底。
            if (request.siegeStrength <= MIN_STRENGTH) {
                return SiegeOutcome.InsufficientData(
                    "攻城方兵力为 ${request.siegeStrength}（≤ 0），攻城数据异常",
                )
            }
            if (request.wallDurability <= MIN_STRENGTH) {
                return SiegeOutcome.InsufficientData(
                    "城防耐久为 ${request.wallDurability}（≤ 0），城防数据异常",
                )
            }
            if (request.reliefStrength <= MIN_STRENGTH) {
                return SiegeOutcome.InsufficientData(
                    "援军兵力为 ${request.reliefStrength}（≤ 0），援军数据异常",
                )
            }
            if (request.reliefArrivalDays < MIN_DAYS) {
                return SiegeOutcome.InsufficientData(
                    "援军到达日数为 ${request.reliefArrivalDays}（≤ 0），行军数据异常",
                )
            }
            // 闸门③：粮道状态未知。情报缺失不猜粮道好坏，交上层补探子回报。
            if (request.grainLine == GrainLineStatus.UNKNOWN) {
                return SiegeOutcome.InsufficientData(
                    "粮道状态未知，无法判定守方耐久衰减口径，需补情报后再判",
                )
            }

            // 缺口分流：围三阙一时先核缺口兵力下限，再算出可投入攻城的剩余兵力。
            val allocation = resolveGapAllocation(request)
            if (allocation is GapAllocationIssue) {
                return SiegeOutcome.Unviable(allocation.reason)
            }
            val gap: GapAllocation = (allocation as GapAllocationOk).value

            // 持久力闸门：众寡悬殊直接弃围，不算日数区间。
            if (request.reliefStrength > request.siegeStrength * RELIEF_OVERWHELM_RATIO) {
                return SiegeOutcome.Unviable(
                    "援军 ${request.reliefStrength} 倍于攻城方 ${request.siegeStrength}，" +
                        "众寡悬殊，围城必为援骑所乘，建议弃围另图",
                )
            }

            val effectiveDurability = effectiveDurability(request)
            val interval = breakInterval(effectiveDurability, gap.assaultStrength)

            // 持久力闸门：破城预计旷日超过上限，师老兵疲，弃围。
            if (interval.upperDays > MAX_SIEGE_DAYS) {
                return SiegeOutcome.Unviable(
                    "保守口径破城需 ${interval.upperDays} 日，超过旷日上限 $MAX_SIEGE_DAYS 日，" +
                        "顿兵坚城下师老兵疲，建议弃围",
                )
            }

            val lead = request.reliefArrivalDays
            val reasons = buildReasons(request, interval, gap, effectiveDurability)

            // 分流①：保守上限也早于援军到达一个临界带宽 → 趁援未至急攻。
            if (interval.upperDays <= lead - CRITICAL_MARGIN_DAYS) {
                return SiegeOutcome.Advised(
                    plan = SiegePlan.STORM_BEFORE_RELIEF,
                    days = interval,
                    allocation = gap,
                    reasons = reasons + "保守口径 ${interval.upperDays} 日破城，" +
                        "早于援军第 $lead 日到达，宜急攻",
                )
            }

            // 分流②：端点与到达日落在临界带宽内 → 临界窗口，取分兵阻援稳妥取向。
            val nearLower = abs(interval.lowerDays - lead) <= CRITICAL_MARGIN_DAYS
            val nearUpper = abs(interval.upperDays - lead) <= CRITICAL_MARGIN_DAYS
            if (nearLower || nearUpper) {
                val gapDays = lead - interval.lowerDays
                return SiegeOutcome.Margin(
                    plan = SiegePlan.DETACH_BLOCK,
                    gapDays = gapDays,
                    allocation = gap,
                    reason = "破城区间 [${interval.lowerDays}, ${interval.upperDays}] 日与援军" +
                        "第 $lead 日到达相错在临界带宽 ${CRITICAL_MARGIN_DAYS} 日内，先后难料；" +
                        "宜分兵扼援道、主力缓攻，视援势再决",
                )
            }

            // 分流③：援军先至。兵力可分则分兵阻援，不足则全师打援。
            if (interval.lowerDays >= lead + CRITICAL_MARGIN_DAYS) {
                if (request.siegeStrength >= request.reliefStrength * DETACH_OUTNUMBER_RATIO) {
                    return SiegeOutcome.Advised(
                        plan = SiegePlan.DETACH_BLOCK,
                        days = interval,
                        allocation = gap,
                        reasons = reasons + "援军第 $lead 日先至，攻城方 ${request.siegeStrength} " +
                            "对援军 ${request.reliefStrength} 可分兵扼援道，主力继续围城",
                    )
                }
                return SiegeOutcome.Advised(
                    plan = SiegePlan.FULL_FORCE_RELIEF,
                    days = interval,
                    allocation = gap,
                    reasons = reasons + "援军第 $lead 日先至，攻城方兵力不足以分兵两头，" +
                        "宜撤围集中全师先歼援军，再图回围",
                )
            }

            // 残余落窗：区间跨在到达日两侧但未触端点带宽，按临界收口，不偷定急攻。
            return SiegeOutcome.Margin(
                plan = SiegePlan.DETACH_BLOCK,
                gapDays = lead - interval.lowerDays,
                allocation = gap,
                reason = "破城区间 [${interval.lowerDays}, ${interval.upperDays}] 日跨援军" +
                    "第 $lead 日到达，胜负一线；宜分兵阻援、缓攻待变",
            )
        }

        /** 缺口分配结果：成功为 [GapAllocation]，不足为带理由的 [GapAllocationIssue]。 */
        private sealed interface GapAllocationResult

        /** 分配成功：携带可用缺口快照。 */
        private data class GapAllocationOk(val value: GapAllocation) : GapAllocationResult

        /** 分配不可行：携带中文理由，交调用方落 Unviable。 */
        private data class GapAllocationIssue(val reason: String) : GapAllocationResult

        /**
         * 缺口分配：留缺口时核下限并扣减攻城兵力；未留缺口返回全兵力确定性零值。
         * 缺口兵力低于下限或抽走后攻城兵力 ≤ 0，均落不可行，不静默按比例克扣。
         */
        private fun resolveGapAllocation(request: SiegeRequest): GapAllocationResult {
            if (!request.leaveGap) {
                return GapAllocationOk(
                    GapAllocation(
                        recommendedGarrison = 0.0,
                        minimumGarrison = 0.0,
                        assaultStrength = request.siegeStrength,
                    ),
                )
            }
            val minimum = GAP_MIN_RATIO * request.siegeStrength
            if (request.gapGarrisonStrength < minimum) {
                return GapAllocationIssue(
                    "缺口驻防兵力 ${request.gapGarrisonStrength} 低于下限 " +
                        "${"%.1f".format(minimum)}（攻城兵力 ${request.siegeStrength} 的 " +
                        "${"%.0f".format(GAP_MIN_RATIO * 100)}%），诱敌不成反被突破，不宜留阙",
                )
            }
            val recommended = GAP_GARRISON_RATIO * request.siegeStrength
            val assault = request.siegeStrength - request.gapGarrisonStrength
            if (assault <= MIN_STRENGTH) {
                return GapAllocationIssue(
                    "缺口守军抽走后攻城兵力为 ${assault}（≤ 0），围城无从着力，不宜留阙",
                )
            }
            return GapAllocationOk(
                GapAllocation(
                    recommendedGarrison = recommended,
                    minimumGarrison = minimum,
                    assaultStrength = assault,
                ),
            )
        }

        /** 有效耐久：粮道断按衰减系数折算，完好按原值；未知已在闸门拒绝。 */
        private fun effectiveDurability(request: SiegeRequest): Double =
            when (request.grainLine) {
                GrainLineStatus.CUT_OFF -> request.wallDurability * CUT_OFF_DECAY_MULTIPLIER
                GrainLineStatus.INTACT -> request.wallDurability
                GrainLineStatus.UNKNOWN -> request.wallDurability
            }

        /**
         * 破城日数区间：点估 = 耐久 ÷（攻城兵力 × 单兵削率），两侧扩半宽后整日取整；
         * 下限夹回 ≥ 1，避免零日破城口径。
         */
        private fun breakInterval(durability: Double, assaultStrength: Double): BreakDaysInterval {
            val raw = durability / (assaultStrength * SIEGE_RATE_PER_SOLDIER)
            val lower = max(MIN_DAYS.toDouble(), ceil(raw - DAY_HALF_WIDTH)).toInt()
            val upper = ceil(raw + DAY_HALF_WIDTH).toInt()
            return BreakDaysInterval(lowerDays = lower, upperDays = max(lower, upper))
        }

        /** 理由记账：按耐久口径 → 兵力分配 → 日数区间固定顺序逐条写明，保证确定性。 */
        private fun buildReasons(
            request: SiegeRequest,
            interval: BreakDaysInterval,
            gap: GapAllocation,
            effectiveDurability: Double,
        ): List<String> {
            val reasons = mutableListOf<String>()
            val grainLabel = when (request.grainLine) {
                GrainLineStatus.CUT_OFF -> "粮道已断，耐久按 ${"%.2f".format(CUT_OFF_DECAY_MULTIPLIER)} 折算"
                GrainLineStatus.INTACT -> "粮道完好，耐久按原值折算"
                GrainLineStatus.UNKNOWN -> "粮道状态未知（闸门应已拒绝）"
            }
            reasons.add("城防耐久 ${request.wallDurability}，$grainLabel，有效耐久 " +
                "${"%.1f".format(effectiveDurability)}")
            if (request.leaveGap) {
                reasons.add("围三阙一：缺口驻防 ${request.gapGarrisonStrength}，建议留守 " +
                    "${"%.1f".format(gap.recommendedGarrison)}，下限 " +
                    "${"%.1f".format(gap.minimumGarrison)}，攻城兵力余 ${gap.assaultStrength}")
            } else {
                reasons.add("未留缺口：攻城兵力全用于攻坚 ${gap.assaultStrength}")
            }
            reasons.add("破城区间 [${interval.lowerDays}, ${interval.upperDays}] 日，" +
                "援军第 ${request.reliefArrivalDays} 日到达，援军兵力 ${request.reliefStrength}")
            return reasons
        }
    }
}

/**
 * 围点打援纯函数顾问（归功能侧）：规则收口在 [SiegeReliefContract.Contract]，
 * 本对象只做门面转发。写法口径同 [CoalitionMarchAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object SiegeReliefAdvisor : SiegeReliefContract {

    /** 决策门面：委托 [SiegeReliefContract.Contract.judge]，纯函数无附加状态。 */
    fun judge(request: SiegeReliefContract.SiegeRequest): SiegeReliefContract.SiegeOutcome =
        SiegeReliefContract.Contract.judge(request)
}
