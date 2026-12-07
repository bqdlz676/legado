package io.legado.app.core.host.restshedweight

/**
 * 双权重排序汇总：统计有效率、平均得分、两段主导分布、得分档位与两方案名次共识。
 * 适用条件：基于 host 已排好的结果二次汇总，不再重算归一化基准；空列表各项记 0。
 */
data class RestshedWeightStats(
    // 有效条目条数：错误码为 0 的样本
    val validCount: Int,
    // 非法条目条数：id 空白、待客数负或间距负的样本
    val invalidCount: Int,
    // 有效条目平均总分；无有效样本记 0.0
    val averageScore: Double,
    // 有效条目待客段贡献均值；无有效样本记 0.0
    val averageGuestContrib: Double,
    // 有效条目间距段贡献均值；无有效样本记 0.0
    val averageDistanceContrib: Double,
    // 待客段主导条数：待客贡献严格大于间距贡献
    val guestDominantCount: Int,
    // 间距段主导条数：间距贡献严格大于待客贡献
    val distanceDominantCount: Int,
    // 两段持平条数：贡献相等，单列避免并入任一段造成偏向
    val tieCount: Int,
    // 高分条数：总分达到高分线
    val highScoreCount: Int,
    // 中分条数：总分落在中分线与高分线之间
    val midScoreCount: Int,
    // 低分条数：总分低于中分线
    val lowScoreCount: Int,
    // 两方案名次一致的条目数：名次表中两边名次相同的样本
    val rankAgreementCount: Int,
    // 均衡方案头名 id；无有效样本记空串
    val topIdBalanced: String,
    // 待客优先方案头名 id；无有效样本记空串
    val topIdGuestFirst: String,
    // 两套方案是否共识头名；两边都为空记 false，避免空对空误判共识
    val schemeAgree: Boolean
) {

    /** 样本总条数：有效与非法之和。 */
    fun totalCount(): Int = validCount + invalidCount

    /** 得分档位条数直引：高+中+低应等于有效条数。 */
    fun scoreBandTotal(): Int = highScoreCount + midScoreCount + lowScoreCount

    companion object {

        /** 汇总入口：以均衡方案分解段做主导与档位统计，另取两方案名次对照。 */
        fun summarize(
            entries: List<RestshedWeightEntry>,
            host: RestshedWeightHost
        ): RestshedWeightStats {
            val ranked = host.rankAll(entries, WeightScheme.BALANCED)
            val valid = ranked.filter { it.isValid() }
            var guestDominant = 0
            var distanceDominant = 0
            var tie = 0
            var high = 0
            var mid = 0
            var low = 0
            var scoreSum = 0.0
            var guestSum = 0.0
            var distanceSum = 0.0
            for (item in valid) {
                scoreSum += item.totalScore
                guestSum += item.guestContrib
                distanceSum += item.distanceContrib
                when {
                    item.guestContrib > item.distanceContrib -> guestDominant += 1
                    item.guestContrib < item.distanceContrib -> distanceDominant += 1
                    else -> tie += 1
                }
                when (host.scoreBand(item.totalScore)) {
                    "高分" -> high += 1
                    "中分" -> mid += 1
                    else -> low += 1
                }
            }
            val averageScore = if (valid.isEmpty()) 0.0 else scoreSum / valid.size
            val averageGuest = if (valid.isEmpty()) 0.0 else guestSum / valid.size
            val averageDistance = if (valid.isEmpty()) 0.0 else distanceSum / valid.size
            val balancedTable = host.rankTable(entries, WeightScheme.BALANCED)
            val guestFirstTable = host.rankTable(entries, WeightScheme.GUEST_FIRST)
            var agreement = 0
            for ((id, rankA) in balancedTable) {
                val rankB = guestFirstTable[id]
                if (rankB != null && rankB == rankA) agreement += 1
            }
            val (balancedTop, guestFirstTop) = host.compareTop(entries)
            val agree = balancedTop != null && balancedTop == guestFirstTop
            return RestshedWeightStats(
                validCount = valid.size,
                invalidCount = ranked.size - valid.size,
                averageScore = averageScore,
                averageGuestContrib = averageGuest,
                averageDistanceContrib = averageDistance,
                guestDominantCount = guestDominant,
                distanceDominantCount = distanceDominant,
                tieCount = tie,
                highScoreCount = high,
                midScoreCount = mid,
                lowScoreCount = low,
                rankAgreementCount = agreement,
                topIdBalanced = balancedTop ?: "",
                topIdGuestFirst = guestFirstTop ?: "",
                schemeAgree = agree
            )
        }
    }
}
