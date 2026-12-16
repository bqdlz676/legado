package io.legado.app.core.text.layout.campaign

/**
 * 单日行军日志。
 *
 * @property day 日序号，从 1 起。
 * @property distanceKm 当日里程；[stalled] 当日为 0。
 * @property stalled 基速折减后低于日行下限，当日停进。
 * @property outOfSupply 当日给养已尽，无粮可支。
 * @property moraleLeft 当日结算后的士气。
 * @property rationJin 当日消耗辎重（斤）；断粮日为 0。
 */
data class DayLog(
    val day: Int,
    val distanceKm: Double,
    val stalled: Boolean,
    val outOfSupply: Boolean,
    val moraleLeft: Int,
    val rationJin: Int,
)

/**
 * 整段行军回执：逐日推演后的里程、给养、士气与标记收口。
 *
 * @property invalid 兵员无效或天数 ≤0，未推演。
 * @property assumed 任一输入走了推定口径（基速/路况/天候）。
 * @property clamped 部队输入有越界被钳。
 * @property stalledCount 停进天数。
 * @property supplyOut 行军中曾断粮。
 * @property disbanded 士气归零、队伍解散，推演提前终止。
 * @property days 实际推演天数；解散则提前停。
 * @property totalKm 累计里程。
 * @property averageKmPerDay 日均里程；无推演记 0。
 * @property supplyOutDay 断粮首日序号；无则 -1。
 * @property disbandedDay 解散日序号；无则 -1。
 * @property logs 逐日日志，与回执同口径只读。
 */
data class MarchResult(
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
    val stalledCount: Int,
    val supplyOut: Boolean,
    val disbanded: Boolean,
    val days: Int,
    val totalKm: Double,
    val averageKmPerDay: Double,
    val supplyOutDay: Int,
    val disbandedDay: Int,
    val logs: List<DayLog>,
)

/**
 * 逐日行军推演：里程按基速叠路况天候折减，辎重按人头日耗扣减，断粮后士气逐日折损，
 * 士气归零即解散停推。
 */
object March {

    /** 日行里程下限：折减后低于此数当日停进；下限之上才计里程。 */
    const val MIN_DAILY_KM: Double = 5.0

    /** 断粮后每日士气折损。 */
    const val MORALE_DRAIN: Int = 5

    /** 每人每日辎重消耗（斤）。 */
    const val RATION_PER_MAN: Int = 3

    fun march(
        force: ForceResult,
        road: RoadResult,
        weather: WeatherResult,
        days: Int,
    ): MarchResult {
        // 天数 ≤0 无从起算：返空回执，不出伪日程。
        if (days <= 0) {
            return empty(invalid = true, assumed = false, clamped = false)
        }
        val troop = force.force
            ?: return empty(invalid = true, assumed = force.assumed, clamped = force.clamped)

        var stockJin = troop.supplyDays * troop.troops * RATION_PER_MAN
        val dailyRation = troop.troops * RATION_PER_MAN
        var morale = troop.morale
        var supplyOutDay = -1
        var disbandedDay = -1
        var supplyOut = false
        var disbanded = false
        var stalledCount = 0
        var totalKm = 0.0
        val logs = mutableListOf<DayLog>()

        var day = 1
        while (day <= days) {
            val rawSpeed = troop.speedBaseKmPerDay * road.coefficient * weather.coefficient
            val stalled = rawSpeed < MIN_DAILY_KM
            // 停进日里程记 0，但日志照记、后续日照走；不许把整段吞掉成空白。
            val distance = if (stalled) 0.0 else rawSpeed

            val fed = stockJin >= dailyRation
            val ration = if (fed) dailyRation else 0
            if (fed) stockJin -= dailyRation else stockJin = 0
            val outOfSupply = !fed
            if (outOfSupply && !supplyOut) {
                supplyOut = true
                supplyOutDay = day
            }

            // 断粮次日起每日减士气；断粮当日尚算支用最后一份，不折损。
            if (supplyOutDay in 1 until day) {
                morale = (morale - MORALE_DRAIN).coerceAtLeast(0)
            }

            totalKm += distance
            if (stalled) stalledCount += 1
            logs += DayLog(day, distance, stalled, outOfSupply, morale, ration)

            // 士气归零即解散：停在 0，不许继续算出负士气。
            if (morale <= 0) {
                disbanded = true
                disbandedDay = day
                break
            }
            day += 1
        }

        val marched = logs.size
        val average = if (marched > 0) totalKm / marched else 0.0
        return MarchResult(
            invalid = false,
            assumed = force.assumed || road.assumed || weather.assumed,
            clamped = force.clamped,
            stalledCount = stalledCount,
            supplyOut = supplyOut,
            disbanded = disbanded,
            days = marched,
            totalKm = totalKm,
            averageKmPerDay = average,
            supplyOutDay = supplyOutDay,
            disbandedDay = disbandedDay,
            logs = logs,
        )
    }

    /** 空回执：计数归零、序号 -1、日志空表。 */
    private fun empty(invalid: Boolean, assumed: Boolean, clamped: Boolean): MarchResult =
        MarchResult(
            invalid = invalid,
            assumed = assumed,
            clamped = clamped,
            stalledCount = 0,
            supplyOut = false,
            disbanded = false,
            days = 0,
            totalKm = 0.0,
            averageKmPerDay = 0.0,
            supplyOutDay = -1,
            disbandedDay = -1,
            logs = emptyList(),
        )
}
