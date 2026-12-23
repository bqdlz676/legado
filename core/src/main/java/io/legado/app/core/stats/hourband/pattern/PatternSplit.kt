package io.legado.app.core.stats.hourband.pattern

import io.legado.app.core.stats.hourband.dist.HourHistogram

/**
 * 把 24 格分布折成六档：每档汇总秒数、笔数与占全天比重。
 *
 * 占比口径与 dist.HourShare 一致：总量为 0 时各档占比全 0.0，不除零；
 * 切片顺序固定为枚举六档序，便于读法件按序取靠前并列档。
 */
object PatternSplit {

    /**
     * 一档汇总切片。
     *
     * @property band 时段档
     * @property seconds 档内累计读数秒数
     * @property count 档内笔数
     * @property share 占全天比重 0..1；全零表恒 0.0
     */
    data class BandSlice(
        val band: PatternBand,
        val seconds: Long,
        val count: Int,
        val share: Double,
    )

    /** 由直方图折六档；空 / 全零输入仍出六档零切片。 */
    fun of(histogram: HourHistogram): List<BandSlice> {
        val total = histogram.totalSeconds
        return PatternBand.values().map { band ->
            val inBand = histogram.buckets.filter { PatternBand.bandOf(it.hour) == band }
            val seconds = inBand.sumOf { it.seconds }
            val count = inBand.sumOf { it.count }
            val share = if (total == 0L) 0.0 else seconds.toDouble() / total.toDouble()
            BandSlice(band, seconds, count, share)
        }
    }
}
