package io.legado.app.core.text.layout.luma

import kotlin.math.roundToInt

/**
 * 分位点查询结果：亮度等级（0..255，空直方图为 null）与三个状态标记。
 *
 * 〔落空桶口径〕分位落在空桶时向左右最近非空桶按桶距线性插值；单侧无可参照桶时用另一侧。
 * 〔稀疏口径〕跳过空桶超上限标 sparse：分布断裂（半页图 / 大块留白），插值只作估值。
 */
data class PercentileResult(
    val level: Int?,
    val empty: Boolean,
    val clamped: Boolean,
    val sparse: Boolean,
)

/**
 * 分位点亮度查询：在直方图累积分布上定位 [p] 处的亮度等级（0..255）。
 *
 * 〔钳制口径〕p 越出 (0,1) 先夹到端点，clamped 置真；不抛参数异常。
 */
object Percentile {

    /** 连续空桶可插值的最大跨度；超过即判稀疏分布。 */
    const val DEFAULT_MAX_GAP: Int = 4

    /** 取 [hist] 上 [p]（0..1）分位亮度；[maxEmptyGap] 为稀疏判定空桶上限。 */
    fun pct(hist: Histogram, p: Double, maxEmptyGap: Int = DEFAULT_MAX_GAP): PercentileResult {
        var clamped = false
        var frac = p
        if (frac < 0.0) { clamped = true; frac = 0.0 }
        if (frac > 1.0) { clamped = true; frac = 1.0 }
        if (hist.total == 0) {
            return PercentileResult(level = null, empty = true, clamped = clamped, sparse = false)
        }

        val counts = hist.counts
        val target = frac * hist.total
        var cum = 0.0
        var k = counts.lastIndex
        for (i in counts.indices) {
            cum += counts[i]
            if (cum >= target - 1e-9) { k = i; break }
        }

        // sparse 是整条分布的断裂属性，与分位是否落在空桶无关：两条支路都要判。
        val sparse = maxEmptyGapRun(counts) > maxEmptyGap

        if (counts[k] > 0) {
            return PercentileResult(bucketLevel(k, counts.size), empty = false, clamped = clamped, sparse = sparse)
        }

        var left = k - 1
        while (left >= 0 && counts[left] == 0) left--
        var right = k + 1
        while (right <= counts.lastIndex && counts[right] == 0) right++

        val level = when {
            left >= 0 && right <= counts.lastIndex -> {
                val span = (right - left).coerceAtLeast(1)
                val t = (k - left).toDouble() / span
                val lv = bucketLevel(left, counts.size) +
                    (bucketLevel(right, counts.size) - bucketLevel(left, counts.size)) * t
                lv.roundToInt().coerceIn(0, 255)
            }
            left >= 0 -> bucketLevel(left, counts.size)
            right <= counts.lastIndex -> bucketLevel(right, counts.size)
            else -> null
        }
        return PercentileResult(level = level, empty = false, clamped = clamped, sparse = sparse)
    }

    /** 分布内相邻非空桶之间的最大连续空桶数；首尾之后的空桶不计入断裂跨度。 */
    private fun maxEmptyGapRun(counts: IntArray): Int {
        var maxRun = 0
        var run = 0
        var seenNonEmpty = false
        for (c in counts) {
            if (c == 0) {
                if (seenNonEmpty) run++
            } else {
                maxRun = maxOf(maxRun, run)
                run = 0
                seenNonEmpty = true
            }
        }
        return maxRun
    }

    /** 桶中心映射到 0..255 亮度；桶宽按 256 等分，中心留出半桶余量。 */
    private fun bucketLevel(index: Int, bins: Int): Int {
        val center = (index + 0.5) * 256.0 / bins - 0.5
        return center.roundToInt().coerceIn(0, 255)
    }
}
