package io.legado.app.core.a2.bucket2

/**
 * bucket2 统计画像只读快照。
 *
 * 为什么用不可变快照：计数在阅读数据链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 分桶 / 分位上报总次数
 * @param sampleCount 累计参与分桶的样本条数
 * @param bucketCount 累计分箱个数
 * @param emptyCount 空样本（INVALID）次数
 * @param degenerateCount 全等退化（ASSUMED 单箱）次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 越界钳制态次数
 * @param invalidCount 非法输入态次数
 * @param outlierCount 累计被标离群的样本条数
 */
data class Bucket2Stats2(
    val rounds: Long,
    val sampleCount: Long,
    val bucketCount: Long,
    val emptyCount: Long,
    val degenerateCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val outlierCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Bucket2Stats2 = Bucket2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：分桶 / 分位 / 离群回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；分箱与插值口径归 [Bucket2]。
 */
class Bucket2Stats2Recorder {

    private var rounds = 0L
    private var sampleCount = 0L
    private var bucketCount = 0L
    private var emptyCount = 0L
    private var degenerateCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var outlierCount = 0L

    /** 上报一次直方图分桶回执。 */
    fun recordHistogram(result: Bucket2Result) {
        rounds++
        sampleCount += result.total
        bucketCount += result.buckets.size
        when (result.mark) {
            Mark2.INVALID -> invalidCount++
            Mark2.ASSUMED -> {
                assumedCount++
                degenerateCount++
            }
            Mark2.CLAMPED -> clampedCount++
            Mark2.PLAIN -> Unit
        }
        if (result.total == 0) emptyCount++
    }

    /** 上报一次分位点回执。 */
    fun recordQuantile(point: QuantilePoint2) {
        rounds++
        when (point.mark) {
            Mark2.INVALID -> {
                invalidCount++
                emptyCount++
            }
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次离群标记回执，累计离群样本条数。 */
    fun recordOutliers(result: OutlierResult2) {
        rounds++
        outlierCount += result.indices.size
        when (result.mark) {
            Mark2.INVALID -> {
                invalidCount++
                emptyCount++
            }
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Bucket2Stats2 =
        Bucket2Stats2(
            rounds = rounds,
            sampleCount = sampleCount,
            bucketCount = bucketCount,
            emptyCount = emptyCount,
            degenerateCount = degenerateCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            outlierCount = outlierCount,
        )
}
