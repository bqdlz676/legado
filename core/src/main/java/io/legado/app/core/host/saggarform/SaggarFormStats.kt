package io.legado.app.core.host.saggarform

/**
 * 匣钵形制批次统计：对一组测算入参做汇总，合法项计入均值与极值，非法项只计数。
 * 设计约束：空列表返回全零确定对象；不抛异常；统计口径复用 Host 的错误码判定。
 */

/**
 * 层数分档键：用于把层数上限归入粗粒度档位，便于批次结构注记。
 */
internal object TierBucket {
    /** 零层：不可叠装。 */
    const val NONE: String = "零层"

    /** 一至三层：低矮叠装。 */
    const val LOW: String = "一至三层"

    /** 四至六层：常规叠装。 */
    const val MID: String = "四至六层"

    /** 七层及以上：高叠装。 */
    const val HIGH: String = "七层以上"
}

/**
 * 批次统计结果。
 * @param total 入参总条数；@param valid 测算有效条数；@param invalid 非法条数。
 * @param avgVolumeMm3 合法件平均内腔容积；@param minVolumeMm3 合法件最小内腔容积。
 * @param maxVolumeMm3 合法件最大内腔容积。
 * @param avgTierCap 合法件平均层数上限；@param totalTierCap 合法件层数上限之和。
 * @param avgHeatCapacity 合法件平均热容量；@param maxHeatCapacity 合法件最大热容量。
 * @param invalidByCode 非法件按错误码计数；@param pieceCountTotal 估装坯件总数。
 * @param tierBuckets 层数档位到条数；仅统计合法件。
 */
data class SaggarFormStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val avgVolumeMm3: Double,
    val minVolumeMm3: Double,
    val maxVolumeMm3: Double,
    val avgTierCap: Double,
    val totalTierCap: Int,
    val avgHeatCapacity: Double,
    val maxHeatCapacity: Double,
    val invalidByCode: Map<Int, Int>,
    val pieceCountTotal: Int,
    val tierBuckets: Map<String, Int>
)

/**
 * 统计计算器：无状态，每次汇总独立成算，避免上一批次残留影响下一批次。
 */
class SaggarFormStatsCalculator {

    /**
     * 汇总入口：逐条调 Host 测算，按 code 分拣后聚合。
     * 为什么不在模型层重复校验：统计与单点测算必须同一口径，复用 Host 可杜绝两套判定分叉。
     */
    fun summarize(inputs: List<SaggarFormInput>): SaggarFormStats {
        // 空态兜底：总条数为零，各均值极值为零，分档与错误码表为空，保证下游读到确定数值。
        if (inputs.isEmpty()) {
            return SaggarFormStats(0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, 0.0, emptyMap(), 0, emptyMap())
        }

        val host = SaggarFormHost()
        var validCount = 0
        var invalidCount = 0
        var volumeSum = 0.0
        var volumeMin = Double.POSITIVE_INFINITY
        var volumeMax = 0.0
        var tierTotal = 0
        var tierSum = 0
        var heatSum = 0.0
        var heatMax = 0.0
        var pieceTotal = 0
        val invalidCode = mutableMapOf<Int, Int>()
        val buckets = mutableMapOf(
            TierBucket.NONE to 0,
            TierBucket.LOW to 0,
            TierBucket.MID to 0,
            TierBucket.HIGH to 0
        )

        for (input in inputs) {
            val result = host.analyze(input)
            if (host.isValid(result)) {
                // 合法件：累加容积、层数、热容、件数；极值用滚动比较，避免二次遍历。
                validCount += 1
                volumeSum += result.volumeMm3
                tierTotal += result.tierCap
                tierSum += result.tierCap
                heatSum += result.heatCapacity
                pieceTotal += host.estimatePieceCount(result)
                if (result.volumeMm3 < volumeMin) volumeMin = result.volumeMm3
                if (result.volumeMm3 > volumeMax) volumeMax = result.volumeMm3
                if (result.heatCapacity > heatMax) heatMax = result.heatCapacity
                // 层数档位：按上限归入四档，边界值随档位定义落档。
                buckets[bucketOf(result.tierCap)] = buckets.getValue(bucketOf(result.tierCap)) + 1
            } else {
                // 非法件：只计数并登记错误码，不参与均值极值，防止零值拉低均值。
                invalidCount += 1
                invalidCode[result.code] = invalidCode.getOrDefault(result.code, 0) + 1
            }
        }

        // 均值以合法件数为分母；无合法件时均值与最小值为零，避免除零与残留无穷大。
        val avgVolume = if (validCount > 0) volumeSum / validCount else 0.0
        val avgTier = if (validCount > 0) tierSum.toDouble() / validCount else 0.0
        val avgHeat = if (validCount > 0) heatSum / validCount else 0.0
        val minVolume = if (validCount > 0) volumeMin else 0.0

        return SaggarFormStats(
            total = inputs.size,
            valid = validCount,
            invalid = invalidCount,
            avgVolumeMm3 = avgVolume,
            minVolumeMm3 = minVolume,
            maxVolumeMm3 = volumeMax,
            avgTierCap = avgTier,
            totalTierCap = tierTotal,
            avgHeatCapacity = avgHeat,
            maxHeatCapacity = heatMax,
            invalidByCode = invalidCode,
            pieceCountTotal = pieceTotal,
            tierBuckets = buckets
        )
    }

    /**
     * 估算一批匣钵的总装坯体积：合法件容积直接相加。
     * 适用条件：各钵独立装烧、不考虑叠层挤占；与平均容积口径不同，此处给总量。
     */
    fun totalPackingVolume(inputs: List<SaggarFormInput>): Double {
        val stats = summarize(inputs)
        // 用均值乘合法件数反推总和，等价于逐条累加，口径与 summarize 一致。
        return stats.avgVolumeMm3 * stats.valid
    }

    /** 有效率：合法件占总条数之比；空批返回零，供批次质量注记。 */
    fun validRate(stats: SaggarFormStats): Double {
        return if (stats.total > 0) stats.valid.toDouble() / stats.total else 0.0
    }

    /** 兜底率：非法件占总条数之比，与有效率互补，口径同 validRate。 */
    fun invalidRate(stats: SaggarFormStats): Double {
        return if (stats.total > 0) stats.invalid.toDouble() / stats.total else 0.0
    }

    /**
     * 层数归档：0 归零层；1–3 归低；4–6 归中；7 及以上归高。
     * 边界写死：3 归低、4 归中、6 归中、7 归高，便于回源核对。
     */
    private fun bucketOf(tier: Int): String {
        return when {
            tier <= 0 -> TierBucket.NONE
            tier <= 3 -> TierBucket.LOW
            tier <= 6 -> TierBucket.MID
            else -> TierBucket.HIGH
        }
    }
}
