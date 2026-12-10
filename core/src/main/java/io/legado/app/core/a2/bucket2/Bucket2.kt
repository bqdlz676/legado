package io.legado.app.core.a2.bucket2

import kotlin.math.floor

/**
 * 直方图与分位内核：等宽 / 等频分桶，P50 / P90 / P99，IQR 离群标记。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 与既有 statx2 / luma 直方图口径并存，本包只服务阅读数据画像，不反向依赖上层。
 */
object Bucket2 {

    /** 非法箱数兜底档位：箱数 ≤0 时取常用十分位，避免除零与空区间。 */
    private const val FALLBACK_BINS: Int = 10

    /** 固定三档分位：中位数、九十、九十九。 */
    private val FIXED_QUANTILES: List<Double> = listOf(0.50, 0.90, 0.99)

    /** 按体例分派分桶入口。 */
    fun build(samples: List<Double>, mode: BinMode2, bins: Int): Bucket2Result =
        when (mode) {
            BinMode2.EQUAL_WIDTH -> equalWidth(samples, bins)
            BinMode2.EQUAL_FREQUENCY -> equalFrequency(samples, bins)
        }

    /**
     * 等宽分桶：区间宽度恒为 (max − min) / bins，端点误差夹回首尾两箱。
     * 箱数 ≤0 判 INVALID 兜底取 10；空样本判 INVALID；全等样本退化为单箱 ASSUMED。
     */
    fun equalWidth(samples: List<Double>, bins: Int): Bucket2Result {
        val invalid = bins <= 0
        val effBins = if (invalid) FALLBACK_BINS else bins
        if (samples.isEmpty()) {
            return Bucket2Result(
                mode = BinMode2.EQUAL_WIDTH,
                buckets = emptyList(),
                edges = emptyList(),
                total = 0,
                min = Double.NaN,
                max = Double.NaN,
                mark = Mark2.INVALID,
            )
        }
        val min = samples.min()
        val max = samples.max()
        if (min == max) {
            return degenerate(BinMode2.EQUAL_WIDTH, samples.size, min, max, invalid)
        }
        val width = (max - min) / effBins
        val counts = LongArray(effBins)
        for (s in samples) {
            var idx = floor((s - min) / width).toInt()
            if (idx < 0) idx = 0
            if (idx >= effBins) idx = effBins - 1
            counts[idx]++
        }
        val buckets = List(effBins) { i ->
            val lo = min + i * width
            val hi = min + (i + 1) * width
            BucketCell2(lo = lo, hi = hi, count = counts[i])
        }
        val edges = List(effBins + 1) { min + it * width }
        return Bucket2Result(
            mode = BinMode2.EQUAL_WIDTH,
            buckets = buckets,
            edges = edges,
            total = samples.size,
            min = min,
            max = max,
            mark = if (invalid) Mark2.INVALID else Mark2.PLAIN,
        )
    }

    /**
     * 等频分桶：排序后按位次切 contiguous 块，各箱计数差不超过 1。
     * 箱数大于样本量时夹回样本量并标 CLAMPED；其余非法 / 退化分支同等宽。
     */
    fun equalFrequency(samples: List<Double>, bins: Int): Bucket2Result {
        val invalid = bins <= 0
        val n = samples.size
        if (n == 0) {
            return Bucket2Result(
                mode = BinMode2.EQUAL_FREQUENCY,
                buckets = emptyList(),
                edges = emptyList(),
                total = 0,
                min = Double.NaN,
                max = Double.NaN,
                mark = Mark2.INVALID,
            )
        }
        val sorted = samples.sorted()
        val min = sorted.first()
        val max = sorted.last()
        if (min == max) {
            return degenerate(BinMode2.EQUAL_FREQUENCY, n, min, max, invalid)
        }
        var effBins = if (invalid) FALLBACK_BINS else bins
        var clamped = false
        // 非法兜底档位不向样本量夹回；仅常规超箱数才夹到样本量并标 CLAMPED。
        if (!invalid && effBins > n) {
            effBins = n
            clamped = true
        }
        val buckets = ArrayList<BucketCell2>(effBins)
        val edges = ArrayList<Double>(effBins + 1)
        edges.add(min)
        for (j in 0 until effBins) {
            val start = floor(j.toDouble() * n / effBins).toInt().coerceIn(0, n)
            val end = floor((j + 1).toDouble() * n / effBins).toInt().coerceIn(start, n)
            val lo = sorted[start]
            val hi = sorted[if (end > start) end - 1 else start]
            buckets.add(BucketCell2(lo = lo, hi = hi, count = (end - start).toLong()))
            edges.add(hi)
        }
        val mark = when {
            invalid -> Mark2.INVALID
            clamped -> Mark2.CLAMPED
            else -> Mark2.PLAIN
        }
        return Bucket2Result(
            mode = BinMode2.EQUAL_FREQUENCY,
            buckets = buckets,
            edges = edges,
            total = n,
            min = min,
            max = max,
            mark = mark,
        )
    }

    /** 固定三档：P50 中位数 / P90 / P99，逐条独立标三态。 */
    fun quantiles(samples: List<Double>): List<QuantilePoint2> =
        FIXED_QUANTILES.map { percentile(samples, it) }

    /**
     * 第 p 分位数：排序后 h = p·(n−1)，相邻两点按小数部分线性插值。
     * p 越界 [0,1] 钳到端点标 CLAMPED；空样本返 NaN 占位标 INVALID，不抛异常。
     */
    fun percentile(samples: List<Double>, p: Double): QuantilePoint2 {
        if (samples.isEmpty()) {
            return QuantilePoint2(p = p, value = Double.NaN, mark = Mark2.INVALID)
        }
        val clamped = p < 0.0 || p > 1.0
        val pc = p.coerceIn(0.0, 1.0)
        val sorted = samples.sorted()
        val n = sorted.size
        if (n == 1) {
            return QuantilePoint2(
                p = p,
                value = sorted[0],
                mark = if (clamped) Mark2.CLAMPED else Mark2.PLAIN,
            )
        }
        val h = pc * (n - 1)
        val i = h.toInt()
        val frac = h - i
        val value = if (i >= n - 1) sorted[n - 1]
        else sorted[i] + frac * (sorted[i + 1] - sorted[i])
        return QuantilePoint2(
            p = p,
            value = value,
            mark = if (clamped) Mark2.CLAMPED else Mark2.PLAIN,
        )
    }

    /**
     * IQR 离群标记：越出 [Q1 − k·IQR, Q3 + k·IQR] 的样本记下标。
     * n < 4 判 ASSUMED（样本不足不判离群）；IQR=0 全等退化判 ASSUMED；空样本判 INVALID。
     */
    fun outliersIqr(samples: List<Double>, k: Double = 1.5): OutlierResult2 {
        if (samples.isEmpty()) {
            return OutlierResult2(
                lowFence = Double.NaN,
                highFence = Double.NaN,
                iqr = Double.NaN,
                indices = emptyList(),
                mark = Mark2.INVALID,
            )
        }
        if (samples.size < 4) {
            return OutlierResult2(
                lowFence = Double.NaN,
                highFence = Double.NaN,
                iqr = Double.NaN,
                indices = emptyList(),
                mark = Mark2.ASSUMED,
            )
        }
        val sorted = samples.sorted()
        val q1 = interp(sorted, 0.25)
        val q3 = interp(sorted, 0.75)
        val iqr = q3 - q1
        if (iqr == 0.0) {
            return OutlierResult2(
                lowFence = q1,
                highFence = q3,
                iqr = 0.0,
                indices = emptyList(),
                mark = Mark2.ASSUMED,
            )
        }
        val low = q1 - k * iqr
        val high = q3 + k * iqr
        val indices = samples.indices.filter { samples[it] < low || samples[it] > high }
        return OutlierResult2(
            lowFence = low,
            highFence = high,
            iqr = iqr,
            indices = indices,
            mark = Mark2.PLAIN,
        )
    }

    /** 全等退化分支：单箱收纳全部样本，标 ASSUMED；非法箱数痕迹保留为 INVALID 优先。 */
    private fun degenerate(
        mode: BinMode2,
        n: Int,
        min: Double,
        max: Double,
        invalid: Boolean,
    ): Bucket2Result {
        val mark = if (invalid) Mark2.INVALID else Mark2.ASSUMED
        return Bucket2Result(
            mode = mode,
            buckets = listOf(BucketCell2(lo = min, hi = max, count = n.toLong())),
            edges = listOf(min, max),
            total = n,
            min = min,
            max = max,
            mark = mark,
        )
    }

    /** 排序数组上的线性插值分位（供 IQR 内部使用，不暴露三态回执）。 */
    private fun interp(sorted: List<Double>, p: Double): Double {
        val n = sorted.size
        val h = p * (n - 1)
        val i = h.toInt()
        val frac = h - i
        return if (i >= n - 1) sorted[n - 1]
        else sorted[i] + frac * (sorted[i + 1] - sorted[i])
    }
}
