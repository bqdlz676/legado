package io.legado.app.core.host.brocadeweight

/**
 * Stats：汇总排序结果的分项总量与概览。
 * 口径：只统计进入结果的条目；被 Host 剔除的非法条目不参与汇总。
 */
class BrocadeWeightStats {

    /** 汇总：空结果返回零值对象，topId 为 null 属合法空态，调用方需自行判空。 */
    fun aggregate(result: RankResult): BrocadeWeightStatsSummary {
        val entries = result.entries
        if (entries.isEmpty()) {
            return BrocadeWeightStatsSummary(
                itemCount = 0,
                totalSilk = 0.0,
                totalDye = 0.0,
                averageTotal = 0.0,
                topId = null
            )
        }
        var totalSilk = 0.0
        var totalDye = 0.0
        var totalScore = 0.0
        for (entry in entries) {
            totalSilk += entry.silkPart
            totalDye += entry.dyePart
            totalScore += entry.total
        }
        return BrocadeWeightStatsSummary(
            itemCount = entries.size,
            totalSilk = totalSilk,
            totalDye = totalDye,
            averageTotal = totalScore / entries.size,
            topId = entries.first().id
        )
    }

    /** 用丝占比：用丝分项 / 两项总分；全零返回 0，避免除零。 */
    fun silkShare(stats: BrocadeWeightStatsSummary): Double {
        val sum = stats.totalSilk + stats.totalDye
        if (sum <= 0.0) return 0.0
        return stats.totalSilk / sum
    }

    /** 成本占比：与用丝占比互补，两者相加为 1（全零时均为 0）。 */
    fun dyeShare(stats: BrocadeWeightStatsSummary): Double {
        val sum = stats.totalSilk + stats.totalDye
        if (sum <= 0.0) return 0.0
        return stats.totalDye / sum
    }

    /** 均衡度：两项占比离 0.5 的距离越小越均衡，返回 0..1，1 为完全对半。 */
    fun balance(stats: BrocadeWeightStatsSummary): Double {
        val share = silkShare(stats)
        val distance = kotlin.math.abs(share - 0.5)
        return (1.0 - 2.0 * distance).coerceIn(0.0, 1.0)
    }

    /** 最高总分：取结果条目里的最大总分；空结果记 0，供档位归一化使用。 */
    fun maxTotal(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.maxOf { it.total }
    }

    /** 最低总分：取结果条目里的最小总分；空结果记 0。 */
    fun minTotal(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.minOf { it.total }
    }

    /** 头部集中度：第一名总分占全部条目总分的比例，值越高榜单越向头部集中。 */
    fun topConcentration(result: RankResult): Double {
        val entries = result.entries
        if (entries.isEmpty()) return 0.0
        val total = entries.sumOf { it.total }
        if (total <= 0.0) return 0.0
        return entries.first().total / total
    }

    /** 档位计数：按轻 / 中 / 重三档汇总条目数，返回齐全映射，空档记 0。 */
    fun tierCounts(result: RankResult): Map<WeightTier, Int> {
        val host = BrocadeWeightHost()
        val maxTotal = maxTotal(result)
        val counts = LinkedHashMap<WeightTier, Int>()
        for (tier in WeightTier.values()) {
            counts[tier] = 0
        }
        for (entry in result.entries) {
            val tier = host.tierOf(entry, maxTotal)
            counts[tier] = (counts[tier] ?: 0) + 1
        }
        return counts
    }

    /** 条目密度：平均每条总分，反映整批纹样用丝与染色的整体偏重程度。 */
    fun averagePerItem(stats: BrocadeWeightStatsSummary): Double {
        if (stats.itemCount == 0) return 0.0
        return (stats.totalSilk + stats.totalDye) / stats.itemCount
    }

    /** 平均每条用丝量：与染色量分开看，判断整批是费丝还是费染。 */
    fun averageSilkPerItem(stats: BrocadeWeightStatsSummary): Double {
        if (stats.itemCount == 0) return 0.0
        return stats.totalSilk / stats.itemCount
    }

    /** 平均每条染色成本：口径与用丝量一致，两项可并排展示。 */
    fun averageDyePerItem(stats: BrocadeWeightStatsSummary): Double {
        if (stats.itemCount == 0) return 0.0
        return stats.totalDye / stats.itemCount
    }

    /** 分值跨度：最高总分减最低总分；空结果记 0，供列表判断是否需要分组刻度。 */
    fun scoreSpan(result: RankResult): Double {
        return maxTotal(result) - minTotal(result)
    }

    /** 末位标识：榜单最后一条；空结果返回 null，调用方自行判空。 */
    fun bottomId(result: RankResult): String? {
        if (result.entries.isEmpty()) return null
        return result.entries.last().id
    }
}
