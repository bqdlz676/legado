package io.legado.app.core.stats.hourband.dist

/**
 * 24 格分布的峰谷判定：峰值格读数最大，谷值格读数最小。
 *
 * 并列口径：格序 0..23 升序遍历，只在严格更大 / 更小时替换，因此并列时取靠前（小时号小）的格。
 * 全零直方图给出空峰值语义：[PeakResult.peak] 与 [PeakResult.trough] 均为 null，
 * 不把零格硬说成峰或谷。
 */
object HourPeak {

    /**
     * 峰谷结果。
     *
     * @property peak 峰值格；全零为 null
     * @property trough 谷值格；全零为 null（含零格的分布里，零格即谷）
     */
    data class PeakResult(
        val peak: HourBucket?,
        val trough: HourBucket?,
    )

    /** 分析直方图峰谷；空表 / 全零表返回双 null。 */
    fun analyze(histogram: HourHistogram): PeakResult {
        if (histogram.totalSeconds == 0L) return PeakResult(null, null)

        var peak: HourBucket? = null
        var trough: HourBucket? = null
        for (bucket in histogram.buckets) {
            val currentPeak = peak
            if (currentPeak == null || bucket.seconds > currentPeak.seconds) peak = bucket
            val currentTrough = trough
            if (currentTrough == null || bucket.seconds < currentTrough.seconds) trough = bucket
        }
        return PeakResult(peak, trough)
    }
}
