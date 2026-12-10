package io.legado.app.core.host.courierform

import kotlin.math.min
import kotlin.math.sqrt

/**
 * 驿程二阶统计：在 Host 一阶汇总之上补充离散度与形态特征。
 * 为什么独立成层：一阶只回答“走多远、站多密”，二阶回答“路程匀不匀、有无断点”，
 * 两层分开便于上层分别复用，也避免 Host 职责膨胀到统计推断。
 */
data class FormStatsSnapshot(
    val totalMiles: Double,
    val gapCount: Int,
    val avgGap: Double,
    val maxGap: Double,
    val minGap: Double,
    val medianGap: Double,
    val q1Gap: Double,
    val q3Gap: Double,
    val gapStdev: Double,
    val coefficientOfVariation: Double,
    val outlierCount: Int,
    val monotonicNonDecreasing: Boolean,
    val zeroGapCount: Int,
    val stopsPerMile: Double,
    val balanceIndex: Double
)

/**
 * 统计计算器：输入必须是已经通过 Host 校验的非负有限里程序列；
 * 本层再做一次防御性过滤，非法序列回退零值快照，保证非空、不崩。
 */
object CourierFormStats {

    /** 由间隙序列计算快照；空表或含非法值时返回零值兜底。 */
    fun snapshot(gaps: List<Double>): FormStatsSnapshot {
        if (gaps.isEmpty()) return emptySnapshot()
        val allValid = gaps.all { it.isFinite() && it >= 0.0 }
        if (!allValid) return emptySnapshot()

        val count = gaps.size
        val total = gaps.sum()
        val avg = total / count
        val sorted = gaps.sorted()
        val median = medianOf(sorted)
        val q1 = percentileOf(sorted, 0.25)
        val q3 = percentileOf(sorted, 0.75)
        val iqr = q3 - q1
        val variance = gaps.map { (it - avg) * (it - avg) }.sum() / count
        val stdev = sqrt(variance)
        // 变异系数 = 标准差 / 均值；均值为 0 时离散度无定义，置 0 兜底。
        val cv = if (avg > 0.0) stdev / avg else 0.0
        // 离群段按 1.5 倍 IQR 上界识别：超出上界的长间隙单独标记，供补站参考。
        val upperFence = q3 + 1.5 * iqr
        val outlierCount = gaps.count { it > upperFence }
        val monotonic = gaps.zipWithNext().all { pair -> pair.second >= pair.first }
        val zeroCount = gaps.count { it == 0.0 }
        // 站密度 = 边数 / 总程；总程为 0 时记 0。平衡指数取 1 减变异系数，越接近 1 越匀。
        val density = if (total > 0.0) count.toDouble() / total else 0.0
        val balance = (1.0 - cv).coerceIn(0.0, 1.0)

        return FormStatsSnapshot(
            totalMiles = total,
            gapCount = count,
            avgGap = avg,
            maxGap = sorted.last(),
            minGap = sorted.first(),
            medianGap = median,
            q1Gap = q1,
            q3Gap = q3,
            gapStdev = stdev,
            coefficientOfVariation = cv,
            outlierCount = outlierCount,
            monotonicNonDecreasing = monotonic,
            zeroGapCount = zeroCount,
            stopsPerMile = density,
            balanceIndex = balance
        )
    }

    /**
     * 中位值：奇数个取正中间一项；偶数个取中间两项算术平均。
     * 为什么不取靠上或靠下那一项：两侧各半，平均后不偏向任一端，样本更稳。
     */
    private fun medianOf(sorted: List<Double>): Double {
        val n = sorted.size
        return if (n % 2 == 1) {
            sorted[n / 2]
        } else {
            (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
        }
    }

    /** 排序数组上的分位插值，口径与 Host.percentile 一致，避免两套插值算法。 */
    private fun percentileOf(sorted: List<Double>, q: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val pos = q.coerceIn(0.0, 1.0) * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = min(lo + 1, sorted.size - 1)
        val frac = pos - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }

    /**
     * 前后半程均值对比：返回后半程均值减前半程均值。
     * 正值说明越走越长，负值说明越走越短；奇数段时中段归入前半程。
     */
    fun halfSplitTrend(gaps: List<Double>): Double {
        if (gaps.isEmpty()) return 0.0
        val mid = (gaps.size + 1) / 2
        val first = gaps.take(mid)
        val second = gaps.drop(mid)
        if (second.isEmpty()) return 0.0
        return second.average() - first.average()
    }

    /** 最长连续相同里程段：识别人为复制粘贴造成的等距铺排。 */
    fun longestEqualRun(gaps: List<Double>): Int {
        var best = 1
        var cur = 1
        for (i in 1 until gaps.size) {
            cur = if (gaps[i] == gaps[i - 1]) cur + 1 else 1
            if (cur > best) best = cur
        }
        return if (gaps.isEmpty()) 0 else best
    }

    /** 分桶粗描：把里程按短/中/长三段计数，供上层画站距分布。 */
    fun bucketize(gaps: List<Double>, shortBound: Double, longBound: Double): List<Int> {
        var short = 0
        var middle = 0
        var long = 0
        for (mile in gaps) {
            if (!mile.isFinite() || mile < 0.0) continue
            when {
                mile <= shortBound -> short += 1
                mile <= longBound -> middle += 1
                else -> long += 1
            }
        }
        return listOf(short, middle, long)
    }

    /** 零值快照：所有数值归 0，单调标记置真，避免空路线被误判为起伏不定。 */
    private fun emptySnapshot(): FormStatsSnapshot = FormStatsSnapshot(
        totalMiles = 0.0,
        gapCount = 0,
        avgGap = 0.0,
        maxGap = 0.0,
        minGap = 0.0,
        medianGap = 0.0,
        q1Gap = 0.0,
        q3Gap = 0.0,
        gapStdev = 0.0,
        coefficientOfVariation = 0.0,
        outlierCount = 0,
        monotonicNonDecreasing = true,
        zeroGapCount = 0,
        stopsPerMile = 0.0,
        balanceIndex = 1.0
    )
}
