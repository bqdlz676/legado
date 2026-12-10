package io.legado.app.core.host.depthweight

/**
 * 印色量双权重排序注记——累计层。
 * 职责：统计跑过多少批、多少条盒次、两套方案各用几次、最近一批均分。
 * 为什么方案计数分两套：台账要比较均衡与省硃优先两套口径的使用频率，不能只记总批数。
 */

/**
 * 排序统计摘要。
 *
 * @property batches 批次数（每次 rank 记一批）
 * @property itemCount 累计盒次条数
 * @property validCount 其中合法条数
 * @property balancedBatches 均衡方案批次数
 * @property savingBatches 省硃优先批次数
 * @property lastTopK 最近一批 TopK 条数
 * @property lastAvgScore 最近一批合法样均分，无合法样记 0
 */
data class DepthWeightStatsModel(
    val batches: Int,
    val itemCount: Int,
    val validCount: Int,
    val balancedBatches: Int,
    val savingBatches: Int,
    val lastTopK: Int,
    val lastAvgScore: Double,
    val highCount: Int,
    val midCount: Int,
    val lowCount: Int,
)

/** 高分档阈值：综合分 ≥0.6 记为高分区。 */
const val SCORE_HIGH = 0.6
/** 中分档阈值：综合分 ≥0.3 且 <0.6 记为中分区。 */
const val SCORE_MID = 0.3

/** 排序累计器：逐条批次入账，快照只读。 */
class DepthWeightStats {

    private var batches: Int = 0
    private var itemCount: Int = 0
    private var validCount: Int = 0
    private var balancedBatches: Int = 0
    private var savingBatches: Int = 0
    private var lastTopK: Int = 0
    private var lastAvgScore: Double = 0.0
    /** 得分分档计数：高/中/低三区，看批次盒次整体成色分布。 */
    private var highCount: Int = 0
    private var midCount: Int = 0
    private var lowCount: Int = 0

    /**
     * 入账一批排序结果。
     * 均分只取合法样：非法样得分是占位零分，混进去会把均分压低、误导口径评估。
     */
    fun record(result: DepthWeightRankResult) {
        batches += 1
        itemCount += result.totalItems
        validCount += result.entries.count { it.valid }
        lastTopK = result.topK.size
        if (result.scheme == SCHEME_SAVING) {
            savingBatches += 1
        } else {
            balancedBatches += 1
        }

        val validEntries = result.entries.filter { it.valid }
        lastAvgScore = if (validEntries.isNotEmpty()) {
            validEntries.map { it.score }.average()
        } else {
            0.0
        }
        // 分档只看合法样；非法样占位零分不进任何成色档。
        for (e in validEntries) {
            when {
                e.score >= SCORE_HIGH -> highCount += 1
                e.score >= SCORE_MID -> midCount += 1
                else -> lowCount += 1
            }
        }
    }

    /** 取当前快照；出只读副本，累计器内部字段不被外部改乱，台账拿到的是当前时点的一份拷贝。 */
    fun snapshot(): DepthWeightStatsModel {
        return DepthWeightStatsModel(
            batches = batches,
            itemCount = itemCount,
            validCount = validCount,
            balancedBatches = balancedBatches,
            savingBatches = savingBatches,
            lastTopK = lastTopK,
            lastAvgScore = lastAvgScore,
            highCount = highCount,
            midCount = midCount,
            lowCount = lowCount,
        )
    }

    /** 非法条数 = 总条数 − 合法条数，派生口径，不另存字段避免两账不一致。 */
    fun invalidCount(): Int = itemCount - validCount

    /** 均衡方案批次占比（0–1），无批次记 0。 */
    fun balancedRatio(): Double {
        if (batches == 0) return 0.0
        return balancedBatches.toDouble() / batches
    }

    /** 省硃优先方案批次占比（0–1），与均衡占比互补。 */
    fun savingRatio(): Double {
        if (batches == 0) return 0.0
        return savingBatches.toDouble() / batches
    }

    /** 合法样占总条数比例（0–1），无入账记 0，与 invalidCount 口径对账。 */
    fun validRatio(): Double {
        if (itemCount == 0) return 0.0
        return validCount.toDouble() / itemCount
    }

    /** 清空累计：换评估轮次前调用，防止两轮口径串账。 */
    fun reset() {
        batches = 0
        itemCount = 0
        validCount = 0
        balancedBatches = 0
        savingBatches = 0
        lastTopK = 0
        lastAvgScore = 0.0
        highCount = 0
        midCount = 0
        lowCount = 0
    }
}
