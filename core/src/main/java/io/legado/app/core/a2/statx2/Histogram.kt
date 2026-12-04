package io.legado.app.core.a2.statx2

/**
 * 直方图分箱结果。
 *
 * @param buckets 各箱样本数，与等宽区间一一对应
 * @param edges 箱边界线，长度为箱数 +1
 * @param degenerate 样本全等（或样本为空），单箱收纳，不再等分
 * @param invalid 箱数 ≤0 判非法，已兜底取 10
 */
data class HistogramResult(
    val buckets: List<Long>,
    val edges: List<Double>,
    val degenerate: Boolean,
    val invalid: Boolean,
)

/**
 * 等宽直方图分箱器。
 *
 * 为什么全等样本退化为单箱：最大最小相等时箱宽为 0，等分公式会除零；单箱收纳
 * 全部样本是唯一不丢点的兜底口径，并标 degenerate 供画像区分。
 */
object Histogram {

    /** 默认兜底箱数：非法箱数未给定时取常用的十分位。 */
    private const val FALLBACK_BINS: Int = 10

    /**
     * 对 [samples] 按 [bins] 等宽分箱。
     *
     * 箱数 ≤0 判 invalid 兜底取 10；空样本与全等样本走退化单箱分支。
     */
    fun build(samples: List<Double>, bins: Int): HistogramResult {
        val invalid = bins <= 0
        val effBins = if (invalid) FALLBACK_BINS else bins
        if (samples.isEmpty()) {
            return HistogramResult(emptyList(), emptyList(), degenerate = true, invalid = invalid)
        }
        val min = samples.min()
        val max = samples.max()
        if (min == max) {
            return HistogramResult(
                buckets = listOf(samples.size.toLong()),
                edges = listOf(min, max),
                degenerate = true,
                invalid = invalid,
            )
        }
        val width = (max - min) / effBins
        val counts = LongArray(effBins)
        for (s in samples) {
            var idx = ((s - min) / width).toInt()
            // 端点浮点误差可能把最后一点挤出箱界，夹回首尾两箱。
            if (idx < 0) idx = 0
            if (idx >= effBins) idx = effBins - 1
            counts[idx]++
        }
        val edges = List(effBins + 1) { min + it * width }
        return HistogramResult(
            buckets = counts.toList(),
            edges = edges,
            degenerate = false,
            invalid = invalid,
        )
    }
}
