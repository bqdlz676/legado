package io.legado.app.core.text.layout.luma

/**
 * 一页亮度直方图：把样本亮度分桶计数，越界样本先钳进 [0,255] 再入桶。
 *
 * 〔钳制口径〕样本亮度 <0 或 >255 一律夹到边界并保留样本（计入 total），clamped 置真；
 * 不丢弃越界样本，避免极端暗 / 亮页被误判为空页。
 * 〔回落口径〕bins <2 或 >256 判 invalid，回落默认 [DEFAULT_BINS] 桶；空输入判 empty，
 * 计数数组为空、total 为 0，下游分位与拉伸端点据此走兜底分支。
 */
data class Histogram(
    val bins: Int,
    val counts: IntArray,
    val total: Int,
    val empty: Boolean,
    val invalid: Boolean,
    val clamped: Boolean,
) {

    companion object {
        /** 桶数越界时的回落档；64 桶对书页亮度分布已足够分辨墨 / 纸两端。 */
        const val DEFAULT_BINS: Int = 64

        /** 由样本亮度序列建直方图；[bins] 越界回落 64 并标 invalid。 */
        fun build(lumas: List<Int>, bins: Int): Histogram {
            val invalid = bins !in 2..256
            val resolvedBins = if (invalid) DEFAULT_BINS else bins
            if (lumas.isEmpty()) {
                return Histogram(
                    bins = resolvedBins,
                    counts = IntArray(0),
                    total = 0,
                    empty = true,
                    invalid = invalid,
                    clamped = false,
                )
            }
            var clamped = false
            val counts = IntArray(resolvedBins)
            var total = 0
            for (raw in lumas) {
                val v = when {
                    raw < 0 -> { clamped = true; 0 }
                    raw > 255 -> { clamped = true; 255 }
                    else -> raw
                }
                // v∈[0,255] 时桶下标恒在 [0, resolvedBins-1]，不会越界。
                counts[v * resolvedBins / 256] += 1
                total += 1
            }
            return Histogram(
                bins = resolvedBins,
                counts = counts,
                total = total,
                empty = false,
                invalid = invalid,
                clamped = clamped,
            )
        }
    }
}
