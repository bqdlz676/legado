package io.legado.app.core.a2.campaign2

import kotlin.math.max

/**
 * 行军域三态判定。
 *
 * 为什么独立成 sealed：行军推进的每个结果都要能区分「原值采用」「越界夹取」「非法兜底」，
 * 上层按分支处理而不是靠布尔标志拼出三态；封成 sealed 后穷举编译期可查。
 */
sealed interface Campaign2Verdict {

    /** 输入在合法区间，里程与补给按原值采用。 */
    object Assumed : Campaign2Verdict

    /** 里程或补给越界被夹到边界，结果落在边界上。 */
    object Clamped : Campaign2Verdict

    /** 输入非法（负目标、非正日程、NaN 等），走兜底默认值，口径不可信。 */
    object Invalid : Campaign2Verdict
}

/**
 * 单日行军记录。
 *
 * @param dayIndex 日程序号（从 0 起）
 * @param planned 当日计划里程（原始入参，未夹取）
 * @param traveled 当日实际推进里程
 * @param supplyBefore 当日扣粮前补给
 * @param supplyAfter 当日扣粮后补给
 * @param halted 当日是否停驻（已到达或补给耗尽）
 * @param arrived 当日结束时是否已抵达目标
 * @param clamped 当日里程是否发生过夹取
 */
data class MarchDay(
    val dayIndex: Int,
    val planned: Double,
    val traveled: Double,
    val supplyBefore: Double,
    val supplyAfter: Double,
    val halted: Boolean,
    val arrived: Boolean,
    val clamped: Boolean,
)

/**
 * 整程行军报告。
 *
 * @param days 逐日记录序列
 * @param targetDistance 目标里程
 * @param totalTraveled 累计推进里程
 * @param arrived 是否已抵达目标
 * @param haltedDays 停驻天数
 * @param clampedDays 发生夹取的天数
 * @param verdict 整程三态判定
 */
data class MarchReport(
    val days: List<MarchDay>,
    val targetDistance: Double,
    val totalTraveled: Double,
    val arrived: Boolean,
    val haltedDays: Int,
    val clampedDays: Int,
    val verdict: Campaign2Verdict,
)

/**
 * 行军推进器：按日程逐日推进、扣粮、判到达并夹取越界里程。
 *
 * 为什么补给衰减按日扣而不是按里程扣：沙盘行军口径里粮草是日程消耗，与当日走多远无关；
 * 按里程扣粮会让急行军额外耗粮，混入本件会改变日程推进语义，故拆到本件之外再议。
 */
object MarchTracker {

    /** 日耗非法（≤0）时的兜底消耗，避免补给永不扣减。 */
    private const val DEFAULT_CONSUMPTION = 1.0

    /** 非法日程兜底保留的天数。 */
    private const val FALLBACK_DAYS = 1

    /**
     * 推进整程行军。
     *
     * @param targetDistance 目标里程（不得为负）
     * @param days 日程天数（必须为正）
     * @param planned 逐日计划里程，缺日按 0 补
     * @param supply 初始补给
     * @param dailyConsumption 日耗补给（≤0 走兜底值）
     */
    fun advance(
        targetDistance: Double,
        days: Int,
        planned: List<Double>,
        supply: Double,
        dailyConsumption: Double,
    ): MarchReport {
        val invalid = targetDistance.isNaN() || targetDistance < 0.0 ||
            days <= 0 || supply.isNaN() || dailyConsumption.isNaN()

        if (invalid) {
            val fallbackDay = MarchDay(
                dayIndex = 0,
                planned = 0.0,
                traveled = 0.0,
                supplyBefore = 0.0,
                supplyAfter = 0.0,
                halted = true,
                arrived = false,
                clamped = false,
            )
            return MarchReport(
                days = listOf(fallbackDay),
                targetDistance = targetDistance.coerceAtLeast(0.0),
                totalTraveled = 0.0,
                arrived = false,
                haltedDays = FALLBACK_DAYS,
                clampedDays = 0,
                verdict = Campaign2Verdict.Invalid,
            )
        }

        val safeConsumption = if (dailyConsumption <= 0.0) DEFAULT_CONSUMPTION else dailyConsumption
        var remainingTarget = targetDistance
        var supplyLeft = max(supply, 0.0)
        var arrived = false
        var totalTraveled = 0.0
        var haltedDays = 0
        var clampedDays = 0
        val records = mutableListOf<MarchDay>()

        for (index in 0 until days) {
            val plannedRaw = planned.getOrElse(index) { 0.0 }
            var dayClamped = false
            var plannedToday = plannedRaw

            if (plannedToday.isNaN()) {
                plannedToday = 0.0
                dayClamped = true
            }
            if (plannedToday < 0.0) {
                plannedToday = 0.0
                dayClamped = true
            }
            val room = max(remainingTarget, 0.0)
            if (plannedToday > room) {
                plannedToday = room
                dayClamped = true
            }

            var halted = false
            var traveled = 0.0
            val supplyBefore = supplyLeft

            when {
                arrived -> {
                    halted = true
                    haltedDays++
                }
                supplyLeft < safeConsumption -> {
                    halted = true
                    haltedDays++
                    supplyLeft = 0.0
                }
                else -> {
                    supplyLeft -= safeConsumption
                    traveled = plannedToday
                    totalTraveled += traveled
                    remainingTarget -= traveled
                    if (remainingTarget <= 1e-9) {
                        arrived = true
                    }
                }
            }

            if (dayClamped) {
                clampedDays++
            }
            records += MarchDay(
                dayIndex = index,
                planned = plannedRaw,
                traveled = traveled,
                supplyBefore = supplyBefore,
                supplyAfter = supplyLeft,
                halted = halted,
                arrived = arrived,
                clamped = dayClamped,
            )
        }

        val verdict = if (clampedDays > 0) {
            Campaign2Verdict.Clamped
        } else {
            Campaign2Verdict.Assumed
        }
        return MarchReport(
            days = records,
            targetDistance = targetDistance,
            totalTraveled = totalTraveled,
            arrived = arrived,
            haltedDays = haltedDays,
            clampedDays = clampedDays,
            verdict = verdict,
        )
    }
}
