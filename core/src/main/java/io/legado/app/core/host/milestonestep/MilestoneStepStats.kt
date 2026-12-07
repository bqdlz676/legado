package io.legado.app.core.host.milestonestep

/**
 * 驿铺阶次汇总：统计一批里程注记在五档上的分布、超长条数、标准条数与各档平均间距。
 * 适用条件：只汇总 host 已落阶的模型；空列表各项记 0，不抛异常。
 */
data class MilestoneStepStats(
    // 五档条数：下标 0 对应十里档，依次到五十里档，顺序与阶表一致
    val tierCounts: List<Int>,
    // 有效落阶条数：含超长但已归五十里档的样本
    val validCount: Int,
    // 非法条数：非正距离与非数值样本
    val invalidCount: Int,
    // 超长条数：间距超过五十里上界、被标注 overExtended 的样本
    val overExtendedCount: Int,
    // 标准条数：落在五十里上界以内、未被标注超长的有效样本
    val standardCount: Int,
    // 主导档序号：条数最多的阶；并列时取序号较小者；无有效样本记 0
    val dominantTierIndex: Int,
    // 全部有效样本平均间距（里）；无有效样本记 0.0
    val overallAverageDistance: Double,
    // 最大有效间距（里）；无有效样本记 0.0
    val maxDistance: Double,
    // 最小有效间距（里）；无有效样本记 0.0
    val minDistance: Double,
    // 各档平均间距：键为阶序号 1 至 5，值为该档距离均值；空档不入表
    val averageByTier: Map<Int, Double>,
    // 各档占有效样本比例：键为阶序号，值为 0 至 1 的比率
    val fillRateByTier: Map<Int, Double>,
    // 非法原因计数：键为错误码，值为条数，便于定位录入错误类型
    val invalidReasonCounts: Map<Int, Int>
) {

    /** 样本总条数：有效与非法之和。 */
    fun totalCount(): Int = validCount + invalidCount

    /** 某档条数直引：序号越界记 0，避免统计侧再判空。 */
    fun countOf(tierIndex: Int): Int {
        val slot = tierIndex - 1
        return if (slot in tierCounts.indices) tierCounts[slot] else 0
    }

    /** 某档占比直引：无有效样本记 0.0，返回值上限为 1.0。 */
    fun fillRateOf(tierIndex: Int): Double = fillRateByTier[tierIndex] ?: 0.0

    companion object {

        /** 汇总入口：一次遍历完成分档计数、超长计数、标准计数与距离累加。 */
        fun summarize(models: List<MilestoneStepModel>): MilestoneStepStats {
            val counts = MutableList(5) { 0 }
            var valid = 0
            var invalid = 0
            var overExtended = 0
            var standard = 0
            var distanceSum = 0.0
            var maxD = 0.0
            var minD = Double.MAX_VALUE
            val sums = HashMap<Int, Double>()
            val sizes = HashMap<Int, Int>()
            val reasonCounts = HashMap<Int, Int>()
            for (model in models) {
                if (!model.isValid()) {
                    invalid += 1
                    val prior = reasonCounts[model.errorCode] ?: 0
                    reasonCounts[model.errorCode] = prior + 1
                    continue
                }
                valid += 1
                distanceSum += model.distanceLi
                if (model.distanceLi > maxD) maxD = model.distanceLi
                if (model.distanceLi < minD) minD = model.distanceLi
                if (model.overExtended) {
                    overExtended += 1
                } else {
                    standard += 1
                }
                val tierIndex = model.tierIndex
                val slot = tierIndex - 1
                if (slot in counts.indices) counts[slot] = counts[slot] + 1
                sums[tierIndex] = (sums[tierIndex] ?: 0.0) + model.distanceLi
                sizes[tierIndex] = (sizes[tierIndex] ?: 0) + 1
            }
            val averages = HashMap<Int, Double>()
            val fillRates = HashMap<Int, Double>()
            for ((index, sum) in sums) {
                val size = sizes[index] ?: 0
                // 档内样本为零时不入均值表，避免除零产生 NaN
                if (size > 0) averages[index] = sum / size
            }
            for (i in counts.indices) {
                val index = i + 1
                fillRates[index] = if (valid == 0) 0.0 else counts[i].toDouble() / valid
            }
            var dominant = 0
            var best = 0
            // 并列取序号较小者：从十里档向后扫，条数严格更大才替换主导档
            for (i in counts.indices) {
                if (counts[i] > best) {
                    best = counts[i]
                    dominant = i + 1
                }
            }
            val overallAverage = if (valid == 0) 0.0 else distanceSum / valid
            val minDistance = if (valid == 0) 0.0 else minD
            return MilestoneStepStats(
                tierCounts = counts,
                validCount = valid,
                invalidCount = invalid,
                overExtendedCount = overExtended,
                standardCount = standard,
                dominantTierIndex = dominant,
                overallAverageDistance = overallAverage,
                maxDistance = maxD,
                minDistance = minDistance,
                averageByTier = averages,
                fillRateByTier = fillRates,
                invalidReasonCounts = reasonCounts
            )
        }
    }
}
