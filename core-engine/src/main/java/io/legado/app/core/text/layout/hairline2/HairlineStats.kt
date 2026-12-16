package io.legado.app.core.text.layout.hairline2

/**
 * 一条入统的线宽样本：档位、是否发丝、是否被对齐挪动、补偿系数。
 * 纯数据快照，不保留坐标与线型，供自检与看板对账。
 */
data class HairlineSample(
    val tier: HairlineWidthTier,
    val hairline: Boolean,
    val adjusted: Boolean,
    val compensation: Float,
)

/**
 * 发丝线只读统计快照：各档次数、发丝 / 对齐次数、平均补偿系数。
 * 字段全为 val；汇总由 companion 完成，不回写入参样本。
 */
data class HairlineStats(
    val tierCounts: Map<HairlineWidthTier, Int>,
    val hairlineCount: Int,
    val adjustedCount: Int,
    val averageCompensation: Float,
) {
    companion object {
        /** 空统计：全零、空映射，避免 0 被误读成「第 0 档有内容」。 */
        val Empty: HairlineStats = HairlineStats(emptyMap(), 0, 0, 0F)

        /**
         * 批量汇总：单趟遍历；平均补偿只在发丝样本上算，非发丝系数恒 1，不参与抬均值。
         */
        fun ofSamples(samples: List<HairlineSample>): HairlineStats {
            if (samples.isEmpty()) return Empty
            val tierCounts = mutableMapOf<HairlineWidthTier, Int>()
            var hairline = 0
            var adjusted = 0
            var compSum = 0F
            var compCount = 0
            for (sample in samples) {
                tierCounts[sample.tier] = (tierCounts[sample.tier] ?: 0) + 1
                if (sample.hairline) hairline += 1
                if (sample.adjusted) adjusted += 1
                if (sample.hairline) {
                    compSum += sample.compensation
                    compCount += 1
                }
            }
            val average = if (compCount == 0) 0F else compSum / compCount
            return HairlineStats(tierCounts, hairline, adjusted, average)
        }
    }
}
