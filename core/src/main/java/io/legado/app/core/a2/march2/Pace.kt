package io.legado.app.core.a2.march2

/**
 * 一个行军日的推进结果。
 *
 * @param day 日序号，0 起
 * @param distance 当日推进里程（就地停驻为 0）
 * @param supplyLeft 当日扣减后补给余量
 * @param starved 当日补给耗尽
 * @param halted 就地停驻，当日里程记 0，推演仍继续到日程结束
 */
data class PaceDay(
    val day: Int,
    val distance: Double,
    val supplyLeft: Double,
    val starved: Boolean,
    val halted: Boolean,
)

/**
 * 一程行军的推进快照。
 *
 * @param days 实际日程；入参 ≤0 判 invalid 取 1
 * @param invalid 日程非法（≤0）被兜底
 * @param starved 程内任一日补给耗尽
 * @param haltedDays 就地停驻天数
 * @param entries 逐日推进记录，按日程排满
 */
data class PaceResult(
    val days: Int,
    val invalid: Boolean,
    val starved: Boolean,
    val haltedDays: Int,
    val entries: List<PaceDay>,
)

/**
 * 日程推进与补给扣减器：逐日推进、扣粮，粮尽就地停驻但不中断整程推演。
 *
 * 为什么粮尽不中断推演：半途停营仍是一条要记账的行军态势，后续日程、位置与
 * 补给余量都要继续算下去；中断会让上层拿不到完整日程表，停驻事实由 starved /
 * halted 外露，而不是抛错或截断列表。
 */
object PaceMarcher {

    /** 日耗兜底默认值；日耗 ≤0 时拉回正值，避免补给永不扣减。 */
    const val DEFAULT_DAILY_CONSUMPTION: Double = 1.0

    /**
     * 按 [schedule] 日程推进，每日里程取 [distances]（缺日补 0），初始补给 [supply]、
     * 日耗 [dailyConsumption]。
     *
     * 日程 ≤0 判 invalid 取 1；补给为负按 0 计；里程为负按 0 计。
     */
    fun march(
        schedule: Int,
        distances: List<Double>,
        supply: Double,
        dailyConsumption: Double,
    ): PaceResult {
        val invalid = schedule <= 0
        val appliedDays = if (invalid) 1 else schedule
        val consumption = if (dailyConsumption <= 0.0) DEFAULT_DAILY_CONSUMPTION else dailyConsumption

        var remaining = supply.coerceAtLeast(0.0)
        val entries = mutableListOf<PaceDay>()
        var starved = false
        var haltedDays = 0

        for (day in 0 until appliedDays) {
            val planned = distances.getOrElse(day) { 0.0 }.coerceAtLeast(0.0)
            var starvedToday = false
            var halted = false
            var distance = planned

            if (remaining <= 0.0) {
                // 前几日已断粮：当日停驻，余量记 0。
                starvedToday = true
                halted = true
                distance = 0.0
            } else if (remaining < consumption) {
                // 当日补给不够一日之耗：耗尽即停驻，不赊粮。
                starvedToday = true
                halted = true
                distance = 0.0
                remaining = 0.0
            } else {
                remaining -= consumption
            }

            if (starvedToday) starved = true
            if (halted) haltedDays++

            entries.add(
                PaceDay(
                    day = day,
                    distance = distance,
                    supplyLeft = remaining,
                    starved = starvedToday,
                    halted = halted,
                ),
            )
        }

        return PaceResult(
            days = appliedDays,
            invalid = invalid,
            starved = starved,
            haltedDays = haltedDays,
            entries = entries,
        )
    }
}
