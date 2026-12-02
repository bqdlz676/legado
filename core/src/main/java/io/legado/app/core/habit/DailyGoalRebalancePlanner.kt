package io.legado.app.core.habit

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 阅读目标单位：分钟 / 页。同一裁决内目标值与各日实绩必须同单位；内核不做单位换算。
 *
 * 为什么独立枚举：目标口径可能是「每日阅读分钟数」也可能是「每日阅读页数」，
 * 达成率、缺口、摊还量全部沿用同一标量；把单位写进类型，调用侧无法把分钟与页混传。
 */
enum class GoalUnit {
    /** 分钟口径：目标值与实绩均为阅读分钟数。 */
    MINUTES,

    /** 页口径：目标值与实绩均为阅读页数。 */
    PAGES,
}

/**
 * 近 N 日单日实绩条目（不可变纯数据；裁决函数只读它，不就地改字段）。
 *
 * @param dateKey 日期字符串（由调用方给定，内核只作留痕标签，不解析日历、不做时区换算）。
 * @param amount 当日实绩；`null` = 当日缺记录：进空值留痕清单，不计负缺口、也不计达标。
 */
data class DayActual(
    val dateKey: String,
    val amount: Int?,
)

/**
 * 目标达成与缺口摊还裁决结果（不可变）：今日达成率、剩余配额、缺口拆分、补读触发态、
 * 未来 D 天每日追加量、超额结转裁剪与封顶标记全部落在这一个类型里，调用侧 `when`
 * 穷尽 sealed 出口后取数，杜绝裸 `null` 与静默降级。
 *
 * @param unit 本次裁决的目标单位（分钟 / 页）。
 * @param target 当日目标值（与 [unit] 同单位，> 0）。
 * @param todayRead 当日已读实绩（与 [unit] 同单位，非负）。
 * @param achievementRate 达成率：[todayRead] / [target]，可 > 1 表示超额；目标为 0 的
 *   非法入口已在外层拒绝，本字段在任何合法输入下不发生除零。
 * @param remainingQuota 剩余配额：今日距达标还差多少（未扣休息日豁免的原始缺口）。
 * @param gapToday 今日计入摊还的缺口：休息日豁免后为 0，其余日等于今日原始缺口。
 * @param historicalGap 历史缺口：近 N 日各日（非空值）未达目标部分之和；休息日不清零它。
 * @param totalGap 待摊还缺口合计：[gapToday] + [historicalGap]。
 * @param makeupTriggered 是否触发补读：缺口达到阈值才摊还，小差额不追债。
 * @param amortization 摊还后未来 [amortizeDays] 天每日追加量；未触发补读时为空列表。
 * @param amortizeDays 本次摊还天数（入参原样回传，供回源核对）。
 * @param dailyAddLimit 每日追加上限（入参原样回传）；每日追加量同时受摊还天数与该上限裁剪。
 * @param carriedSurplus 超额结转量：超出目标的部分在结转上限内保留，超出部分不滚雪球。
 * @param clippedSurplus 被结转上限裁掉的超额部分：[todayRead] - [target] - [carriedSurplus]。
 * @param capped 是否已封顶：当日已读达到 / 超过用户设定的单日上限。
 * @param isRestDay 本次裁决是否为休息日：休息日不计今日缺口，但历史缺口保留不清零。
 * @param unAmortizedResidual 受每日追加上限裁剪后仍未能摊还的缺口余量；上限足以覆盖时为 0。
 * @param missingHistoryDates 历史序列中实绩为空的日期标签，按原始出现顺序留痕。
 */
data class GoalPlan(
    val unit: GoalUnit,
    val target: Int,
    val todayRead: Int,
    val achievementRate: Double,
    val remainingQuota: Int,
    val gapToday: Int,
    val historicalGap: Int,
    val totalGap: Int,
    val makeupTriggered: Boolean,
    val amortization: List<Int>,
    val amortizeDays: Int,
    val dailyAddLimit: Int,
    val carriedSurplus: Int,
    val clippedSurplus: Int,
    val capped: Boolean,
    val isRestDay: Boolean,
    val unAmortizedResidual: Int,
    val missingHistoryDates: List<String>,
)

/**
 * 裁决封闭三态：正常出计划 / 数据不足 / 不可受理，互斥禁 `null`。
 *
 * - [Planned]：入参与历史序列可裁决，口径出齐。
 * - [InsufficientData]：历史序列缺失、为空或全为空值，历史缺口无从推算（独立于非法参数）。
 * - [Unacceptable]：目标非正、实绩为负 / 越界、天数或上限非法等字段级问题；不猜默认值。
 */
sealed interface GoalRebalanceOutcome {

    /** 有效裁决：[plan] 为完整目标计划。 */
    data class Planned(val plan: GoalPlan) : GoalRebalanceOutcome

    /** 数据不足：历史实绩不可用，无法推算历史缺口；原因见 [reason]。 */
    data class InsufficientData(val reason: String) : GoalRebalanceOutcome

    /** 不可受理：字段非法，整批不出局部结果；原因见 [reason]。 */
    data class Unacceptable(val reason: String) : GoalRebalanceOutcome
}

/**
 * 阅读「每日目标达成率与缺口补读摊还」纯 JVM 内核裁决器。
 *
 * 为什么归 core：给定目标值、当日实绩与近 N 日历史后的达成率、缺口拆分、补读摊还与
 * 超额结转都是纯规则裁决；本件不读系统时钟、不读网络、不落盘、不调通知、不持有视图
 * 状态，日期标签全部由入参注入。打卡记录落库、提醒推送、多端同步归接线层。
 *
 * 〔口径冻结〕
 * - 达成率 = 当日已读 / 目标；可 > 1 表示超额；目标为 0 的入口在参数闸拒绝，分母不除零。
 * - 小差额不追债：合计缺口小于 [gapThreshold] 不触发补读，避免焦虑式逐日追债。
 * - 摊还双约束：摊还天数与每日追加上限同时生效，每日追加量取两者更严者；上限不足以
 *   覆盖全部缺口时，余量记 [GoalPlan.unAmortizedResidual]，不静默抹平。
 * - 休息日：不计今日缺口，但历史缺口保留不清零；历史缺口达到阈值仍照常摊还。
 * - 超额结转只在上限内保留，超出部分裁剪丢弃，不向下日无限滚雪球。
 * - 脏数据：历史实绩为负 / 越界整批拒绝；当日缺记录（空值）留痕不进缺口合计。
 *
 * 本件纯函数、确定性：同输入两次调用结果一致；不抛运行时异常，所有边界走 sealed 出口。
 */
object DailyGoalRebalancePlanner {

    // ---- 判定常量（集中一处，禁散落魔法数；规格切片无对应条文，均为兜底取值并记理由） ----

    /**
     * 默认缺口阈值：1 单位。**兜底取值，非规格行号**：缺口为 0 或 1 单位的差额视为噪声，
     * 不触发补读追债；接线层可通过 [gapThreshold] 按单位（分钟 / 页）覆盖。
     */
    const val DEFAULT_GAP_THRESHOLD: Int = 1

    /**
     * 默认摊还天数：3 天。**兜底取值，非规格行号**：常见习惯追踪产品把短期缺口平摊到
     * 近三日，避免单日补读量过大劝退；接线层可通过 [amortizeDays] 覆盖。
     */
    const val DEFAULT_AMORTIZE_DAYS: Int = 3

    /**
     * 默认每日追加上限：30 单位。**兜底取值，非规格行号**：单日追加阅读量不超过 30 单位，
     * 防止缺口一次性压垮当日排期；接线层可通过 [dailyAddLimit] 覆盖。
     */
    const val DEFAULT_DAILY_ADD_LIMIT: Int = 30

    /**
     * 单日实绩合法上界：10_000 单位。依据：任务书边界「单日实绩 >10000 分钟」判越界；
     * 页口径同借该上界，超过即字段非法拒绝。
     */
    const val MAX_DAILY_AMOUNT: Int = 10_000

    /**
     * 裁决入口：参数闸 → 历史数据闸 → 缺口合计 → 阈值判补读 → 双约束摊还 → 超额结转裁剪。
     * 校验顺序固定：目标 / 当日实绩 / 上限 / 天数 / 阈值 → 历史序列存在性 → 逐条历史字段。
     * 本函数纯：不读时钟、不抛异常、不就地改动入参。
     *
     * @param unit 目标单位（分钟 / 页）。
     * @param target 当日目标值；须 > 0。
     * @param todayRead 当日已读实绩；须在 [0, MAX_DAILY_AMOUNT] 闭区间内。
     * @param history 近 N 日实绩序列；为 `null` 或空列表 / 全空值出 [InsufficientData]。
     * @param isRestDay 是否休息日：true 时今日缺口不计入摊还，历史缺口不清零。
     * @param dailyCap 用户设定的单日上限；须 ≥ 0，0 表示不设封顶。
     * @param amortizeDays 摊还天数；须 ≥ 1。
     * @param dailyAddLimit 每日追加上限；须 ≥ 0。
     * @param surplusCarryCap 超额结转上限；为 `null` 时回落为一个目标量（[target]）；须 ≥ 0。
     * @param gapThreshold 触发补读的缺口阈值；须 ≥ 0，默认 [DEFAULT_GAP_THRESHOLD]。
     */
    fun plan(
        unit: GoalUnit,
        target: Int,
        todayRead: Int,
        history: List<DayActual>?,
        isRestDay: Boolean,
        dailyCap: Int,
        amortizeDays: Int = DEFAULT_AMORTIZE_DAYS,
        dailyAddLimit: Int = DEFAULT_DAILY_ADD_LIMIT,
        surplusCarryCap: Int? = null,
        gapThreshold: Int = DEFAULT_GAP_THRESHOLD,
    ): GoalRebalanceOutcome {
        // 边界分支一：参数级非法——目标非正、当日实绩越界、上限 / 天数 / 阈值非法，整批拒绝。
        if (target <= 0) {
            return GoalRebalanceOutcome.Unacceptable(
                "目标值 $target 非正：目标须 > 0（分母为 0 不可作达成率基准，避免除零）",
            )
        }
        if (todayRead < 0) {
            return GoalRebalanceOutcome.Unacceptable(
                "当日已读 $todayRead 为负：实绩口径非法",
            )
        }
        if (todayRead > MAX_DAILY_AMOUNT) {
            return GoalRebalanceOutcome.Unacceptable(
                "当日已读 $todayRead 超过单日合法上界 $MAX_DAILY_AMOUNT：疑似脏数据",
            )
        }
        if (dailyCap < 0) {
            return GoalRebalanceOutcome.Unacceptable("单日上限 $dailyCap 为负：上限须 ≥ 0")
        }
        if (amortizeDays < 1) {
            return GoalRebalanceOutcome.Unacceptable("摊还天数 $amortizeDays 非法：须 ≥ 1")
        }
        if (dailyAddLimit < 0) {
            return GoalRebalanceOutcome.Unacceptable("每日追加上限 $dailyAddLimit 为负：须 ≥ 0")
        }
        if (gapThreshold < 0) {
            return GoalRebalanceOutcome.Unacceptable("缺口阈值 $gapThreshold 为负：须 ≥ 0")
        }
        val carryCap = surplusCarryCap ?: target
        if (carryCap < 0) {
            return GoalRebalanceOutcome.Unacceptable("结转上限 $carryCap 为负：须 ≥ 0")
        }

        // 边界分支二：历史序列缺失 / 为空——历史缺口无从推算，独立于非法参数出数据不足态。
        if (history == null || history.isEmpty()) {
            return GoalRebalanceOutcome.InsufficientData(
                "近 N 日实绩序列缺失或为空，历史缺口无法裁决",
            )
        }

        // 边界分支三：逐条历史字段校验；空值留痕，非空值为负 / 越界整批拒绝。
        val missingHistoryDates = mutableListOf<String>()
        history.forEachIndexed { index, entry ->
            val amount = entry.amount
            when {
                amount == null -> missingHistoryDates += entry.dateKey
                amount < 0 -> return GoalRebalanceOutcome.Unacceptable(
                    "第 $index 条历史实绩（${entry.dateKey}）为负：缺口口径非法",
                )
                amount > MAX_DAILY_AMOUNT -> return GoalRebalanceOutcome.Unacceptable(
                    "第 $index 条历史实绩（${entry.dateKey}）超过单日合法上界 $MAX_DAILY_AMOUNT：疑似脏数据",
                )
            }
        }
        if (missingHistoryDates.size == history.size) {
            return GoalRebalanceOutcome.InsufficientData(
                "近 N 日实绩全部为空值，历史缺口无法裁决",
            )
        }

        // 达成率：分母 target 已在参数闸保证 > 0，此处不发生除零。
        val achievementRate = todayRead.toDouble() / target.toDouble()

        // 今日缺口与剩余配额：剩余配额取未扣休息日豁免的原始差额。
        val rawGapToday = max(0, target - todayRead)
        val gapToday = if (isRestDay) 0 else rawGapToday
        val remainingQuota = rawGapToday

        // 历史缺口：非空值日逐目补足；空值日只留痕，不猜 0 实绩以外的口径。
        val historicalGap = history.mapNotNull { it.amount }.sumOf { max(0, target - it) }
        val totalGap = gapToday + historicalGap

        // 封顶：当日已读达到 / 超过单日上限；上限为 0 表示不设封顶，恒未封顶。
        val capped = dailyCap > 0 && todayRead >= dailyCap

        // 超额与结转裁剪：超额只在上限内保留，超出部分丢弃不滚雪球。
        val surplus = max(0, todayRead - target)
        val carriedSurplus = min(surplus, carryCap)
        val clippedSurplus = surplus - carriedSurplus

        // 阈值判补读：缺口小于阈值不触发；休息日今日缺口豁免后仍由历史缺口决定。
        val makeupTriggered = totalGap >= gapThreshold && totalGap > 0

        // 双约束摊还：日均摊还量与每日追加上限取更严者；按日贪心分配，余量记残差。
        val amortization: List<Int>
        val unAmortizedResidual: Int
        if (!makeupTriggered) {
            amortization = emptyList()
            unAmortizedResidual = 0
        } else {
            val basePerDay = ceil(totalGap.toDouble() / amortizeDays.toDouble()).toInt()
            val perDay = min(basePerDay, dailyAddLimit)
            val schedule = mutableListOf<Int>()
            var residual = totalGap
            repeat(amortizeDays) {
                val part = min(perDay, residual)
                schedule += part
                residual -= part
            }
            amortization = schedule.toList()
            unAmortizedResidual = max(0, residual)
        }

        val plan = GoalPlan(
            unit = unit,
            target = target,
            todayRead = todayRead,
            achievementRate = achievementRate,
            remainingQuota = remainingQuota,
            gapToday = gapToday,
            historicalGap = historicalGap,
            totalGap = totalGap,
            makeupTriggered = makeupTriggered,
            amortization = amortization,
            amortizeDays = amortizeDays,
            dailyAddLimit = dailyAddLimit,
            carriedSurplus = carriedSurplus,
            clippedSurplus = clippedSurplus,
            capped = capped,
            isRestDay = isRestDay,
            unAmortizedResidual = unAmortizedResidual,
            missingHistoryDates = missingHistoryDates.toList(),
        )
        return GoalRebalanceOutcome.Planned(plan)
    }
}
