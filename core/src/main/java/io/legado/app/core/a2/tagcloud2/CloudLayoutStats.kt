package io.legado.app.core.a2.tagcloud2

/**
 * 云布局统计只读快照：标签总数、装箱数、溢出数、非法批次与平均权重；冻结一帧对账。
 *
 * 为什么用不可变快照：编排与溢出两支路陆续累加，直接暴露可变字段会让上层读到
 * 半更新状态；快照冻结同一批回执，平均权重与各计数口径一致。
 *
 * @param tagCount 参与排布的标签总数（去空白后）
 * @param placedCount 装入网格的标签数
 * @param overflowCount 溢出降档的标签数
 * @param invalidCount 落 Invalid 的批次数
 * @param averageWeight 装箱标签平均权重；无装箱标签为 0，不除零
 */
data class CloudLayoutStats(
    val tagCount: Long,
    val placedCount: Long,
    val overflowCount: Long,
    val invalidCount: Long,
    val averageWeight: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val EMPTY: CloudLayoutStats = CloudLayoutStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：装箱回执、溢出回执与非法批次就地递增，[snapshot] 冻结一帧上报。
 *
 * 为什么分记录入口：装箱标签带权重进均值，溢出与非法只计数；合在一个入口会强迫
 * 上游先完成装箱再上报编排账，云热页拿不到实时溢出计数。
 */
class CloudLayoutStatsRecorder {

    private var tagCount = 0L
    private var placedCount = 0L
    private var overflowCount = 0L
    private var invalidCount = 0L
    private var weightSum = 0L
    private var weightSamples = 0L

    /** 上报一条装箱标签：按权重计入均值样本。 */
    fun recordPlaced(weight: Int) {
        tagCount++
        placedCount++
        val safe = if (weight < 0) 0 else weight
        weightSum += safe.toLong()
        weightSamples++
    }

    /** 上报一条溢出标签：计入总数与溢出数，不进权重均值。 */
    fun recordOverflow() {
        tagCount++
        overflowCount++
    }

    /** 上报一批非法编排：只计非法批次，不计标签。 */
    fun recordInvalid() {
        invalidCount++
    }

    /** 冻结当前一帧为只读快照；均值按装箱样本摊，无样本回 0.0。 */
    fun snapshot(): CloudLayoutStats {
        val average = if (weightSamples > 0L) {
            weightSum.toDouble() / weightSamples.toDouble()
        } else {
            0.0
        }
        return CloudLayoutStats(
            tagCount = tagCount,
            placedCount = placedCount,
            overflowCount = overflowCount,
            invalidCount = invalidCount,
            averageWeight = average,
        )
    }
}
