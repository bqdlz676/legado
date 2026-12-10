package io.legado.app.core.stats.heat.streak

import io.legado.app.core.stats.heat.day.DayKey
import java.util.TreeMap

/**
 * 日读数汇总回执（不可变纯数据）。
 *
 * @property totalSeconds 区间内阅读秒数总和（零值日计 0，负数已钳 0）
 * @property activeDays 有读日数（秒数 > 0 的天数）
 * @property dailyAverage 日均秒数 = 总秒数 / 有读日数；无读日不摊薄，空集兜底 0.0
 * @property peakDay 峰值日；并列最大值取日期较早者；全空 / 全零为 null
 * @property peakSeconds 峰值日秒数；无有读日为 0
 */
data class HeatStats(
    val totalSeconds: Long,
    val activeDays: Int,
    val dailyAverage: Double,
    val peakDay: DayKey?,
    val peakSeconds: Long,
) {

    companion object {

        /** 空集兜底回执：总量 / 天数 / 均值 / 峰值全部归零，峰值日为 null。 */
        val EMPTY: HeatStats = HeatStats(0L, 0, 0.0, null, 0L)

/**
 * 汇总纯函数件：总读数、有读日数、日均、峰值日。
 *
 * 除零兜底：有读日数为 0 时日均取 0.0，不做除以零；同日重复取最大；峰值并列按日期升序，
 * 严格更大才替换，较早日期稳定保留。
 */
object HeatStatsAggregator {

    /**
     * 汇总日读数列表。
     *
     * @param readings 日读数列表；同日重复取最大，负值按 0
     */
    fun summarize(readings: List<DayAmount>): HeatStats {
        val byDay = TreeMap<DayKey, Long>()
        for (entry in readings) {
            val clamped = if (entry.seconds < 0L) 0L else entry.seconds
            val previous = byDay[entry.day]
            if (previous == null || clamped > previous) {
                byDay[entry.day] = clamped
            }
        }
        if (byDay.isEmpty()) return HeatStats.EMPTY

        var total = 0L
        var active = 0
        var peakDay: DayKey? = null
        var peak = 0L
        for ((day, seconds) in byDay) {
            total += seconds
            if (seconds > 0L) {
                active += 1
                if (peakDay == null || seconds > peak) {
                    peak = seconds
                    peakDay = day
                }
            }
            if (byDay.isEmpty()) return EMPTY

            var total = 0L
            var active = 0
            var peakDay: DayKey? = null
            var peak = 0L
            for ((day, seconds) in byDay) {
                total += seconds
                if (seconds > 0L) {
                    active += 1
                    if (peakDay == null || seconds > peak) {
                        peak = seconds
                        peakDay = day
                    }
                }
            }
            val average = if (active == 0) 0.0 else total.toDouble() / active
            return HeatStats(
                totalSeconds = total,
                activeDays = active,
                dailyAverage = average,
                peakDay = peakDay,
                peakSeconds = peak,
            )
        }
    }
}
