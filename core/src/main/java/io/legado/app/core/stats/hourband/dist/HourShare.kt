package io.legado.app.core.stats.hourband.dist

/**
 * 每格读数占比：格内秒数 / 全天总秒数。
 *
 * 除零口径：总量为 0 时 24 格占比全给 0.0，不做除法、不出 NaN / 无穷大；
 * 非全零时占比落在 0..1，合计趋近 1（浮点误差由上层展示侧兜底）。
 */
object HourShare {

    /**
     * 一格占比条目。
     *
     * @property hour 整点 0..23
     * @property seconds 该格秒数
     * @property share 占全天比重 0..1；全零表恒 0.0
     */
    data class ShareBucket(
        val hour: Int,
        val seconds: Long,
        val share: Double,
    )

    /** 由直方图逐格算占比；顺序与 24 格一致。 */
    fun of(histogram: HourHistogram): List<ShareBucket> {
        val total = histogram.totalSeconds
        return histogram.buckets.map { bucket ->
            val share = if (total == 0L) 0.0 else bucket.seconds.toDouble() / total.toDouble()
            ShareBucket(bucket.hour, bucket.seconds, share)
        }
    }
}
