package io.legado.app.core.host.rodmarionetteweight

// 排序结果汇总：统计有效 / 非法条目、两段段分均值与榜首剧目。
// 汇总只认 valid 条目；非法条目的段分为失败占位零，不参与均值。

/** 汇总结果契约。schemeName 记录本批使用的权重方案，便于两套方案对照。 */
data class RodmarionetteWeightStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgTotal: Double,
    val avgFreedomSeg: Double,
    val avgDurationSeg: Double,
    val segmentGap: Double,
    val topOneId: String,
    val topOneFreedomLabel: String,
    val topOneDurationLabel: String,
    val schemeName: String
) {
    /** 有效占比：排期页据此判断这批候选是否可进入演出计划。 */
    val validRatio: Double
        get() = if (total <= 0) 0.0 else validCount.toDouble() / total
}

/** 汇总计算器。无状态纯函数。 */
class RodmarionetteWeightStatsCalculator {

    /** 主汇总入口。空结果返回全零兜底；
     *  适用条件：传入结果来自 RodmarionetteWeightHost.rank。 */
    fun summarize(result: WeightRankResult, schemeName: String): RodmarionetteWeightStats {
        val entries = result.entries
        if (entries.isEmpty()) {
            return emptyStats(schemeName)
        }

        val valid = entries.filter { it.valid }
        val invalid = entries.filter { !it.valid }
        val total = entries.size

        var totalSum = 0.0
        var freedomSum = 0.0
        var durationSum = 0.0
        for (entry in valid) {
            totalSum += entry.breakdown.total
            freedomSum += entry.breakdown.freedomScore
            durationSum += entry.breakdown.durationScore
        }

        val topOne = valid.firstOrNull()
        val topOneId = topOne?.id ?: ""
        val avgFreedom = mean(freedomSum, valid.size)
        val avgDuration = mean(durationSum, valid.size)
        // 段分差为正说明这批剧目偏自由度，为负说明偏时长，供方案对照参考。
        val segmentGap = avgFreedom - avgDuration
        return RodmarionetteWeightStats(
            total = total,
            validCount = valid.size,
            invalidCount = invalid.size,
            avgTotal = mean(totalSum, valid.size),
            avgFreedomSeg = avgFreedom,
            avgDurationSeg = avgDuration,
            segmentGap = segmentGap,
            topOneId = topOneId,
            topOneFreedomLabel = topOne?.breakdown?.freedomScore?.let { WeightSegmentLabel.of(it) } ?: "",
            topOneDurationLabel = topOne?.breakdown?.durationScore?.let { WeightSegmentLabel.of(it) } ?: "",
            schemeName = schemeName
        )
    }

    /** 均值 helper：样本数为零时返回零，不做除零。 */
    private fun mean(sum: Double, count: Int): Double {
        return if (count <= 0) 0.0 else sum / count
    }

    /** 空结果兜底：字段全部置零，榜首记空串。 */
    private fun emptyStats(schemeName: String): RodmarionetteWeightStats {
        return RodmarionetteWeightStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            avgTotal = 0.0,
            avgFreedomSeg = 0.0,
            avgDurationSeg = 0.0,
            segmentGap = 0.0,
            topOneId = "",
            topOneFreedomLabel = "",
            topOneDurationLabel = "",
            schemeName = schemeName
        )
    }
}
