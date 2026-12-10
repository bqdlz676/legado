package io.legado.app.core.host.torquewweight

/**
 * 双权重聚合宿主：统计有效与非法计数、综合分极值均值、单项最优井次。
 * 口径取舍：非法条目只计入 invalidCount，不摊进综合分极值与均值。
 */
class TorquewweightStats {

    /**
     * 汇总入口：遍历排序条目清单，有效条目累加综合分并找两类单项最优。
     * 空清单口径：返回全零统计，极值与均值为 0.0，标识为空串，不抛异常。
     */
    fun summarize(items: List<RankedItem>, scheme: WeightScheme): WeightStats {
        var total = 0
        var valid = 0
        var invalid = 0
        var scoreSum = 0.0
        var minScore = 0.0
        var maxScore = 0.0
        var topId = ""
        var bestOutputId = ""
        var lowestRopeId = ""
        var bestOutput = -1.0
        var lowestRope = Double.POSITIVE_INFINITY

        for (item in items) {
            total += 1
            if (!item.isOk) {
                // 非法条目：只计次，综合分与单项最优都不参与
                invalid += 1
                continue
            }
            valid += 1
            scoreSum += item.score
            minScore = if (valid == 1) item.score else minOf(minScore, item.score)
            maxScore = if (valid == 1) item.score else maxOf(maxScore, item.score)
            // 综合分最高者即榜首；并列时名次靠前者已由 Host 排序保证
            if (item.rank == 1) topId = item.record.id
            // 出力比单项最优：按原始出力比比较，并列取标识靠前者
            if (item.record.outputRatio > bestOutput) {
                bestOutput = item.record.outputRatio
                bestOutputId = item.record.id
            }
            // 绳耗单项最优：绳耗越低越好，并列取标识靠前者
            if (item.record.ropeCost < lowestRope) {
                lowestRope = item.record.ropeCost
                lowestRopeId = item.record.id
            }
        }

        // 均值以有效条目数为分母；分母为零返回 0.0，禁止除零
        val averageScore = if (valid > 0) scoreSum / valid else 0.0
        // 残缺率以总条目为分母；无条目时为零
        val invalidRatio = if (total > 0) invalid.toDouble() / total else 0.0

        return WeightStats(
            total = total,
            validCount = valid,
            invalidCount = invalid,
            minScore = minScore,
            maxScore = maxScore,
            averageScore = averageScore,
            topId = topId,
            bestOutputId = bestOutputId,
            lowestRopeId = lowestRopeId,
            invalidRatio = invalidRatio,
            schemeCode = scheme.code
        )
    }

    /**
     * 单条便捷汇总：注记页只落一条井次时直接取统计对象。
     */
    fun summarizeOne(item: RankedItem, scheme: WeightScheme): WeightStats {
        return summarize(listOf(item), scheme)
    }

    /**
     * 空清单兜底：与 summarize(emptyList(), scheme) 等价，显式表达"无井次可排序"。
     */
    fun empty(scheme: WeightScheme): WeightStats {
        return summarize(emptyList(), scheme)
    }

    /**
     * 有效条目数：总数减无效数，供比例计算与表单前置判断复用。
     */
    fun validCount(stats: WeightStats): Int {
        return stats.total - stats.invalidCount
    }

    /**
     * 榜首是否明确：有效条目非空且 topId 非空串。
     */
    fun hasWinner(stats: WeightStats): Boolean {
        return validCount(stats) > 0 && stats.topId.isNotEmpty()
    }

    /**
     * 综合分档位：按均值归入偏弱、中等、较好三档写法，阈值取 0.35 与 0.65。
     * 无有效条目时返回"评分不明"。
     */
    fun scoreBand(stats: WeightStats): String {
        if (validCount(stats) <= 0) return "评分不明"
        return when {
            stats.averageScore < 0.35 -> "偏弱"
            stats.averageScore < 0.65 -> "中等"
            else -> "较好"
        }
    }

    /**
     * 双段是否均衡：榜首条目两段占比差不超过 0.25 视为均衡，否则偏倚单段。
     * 口径：以榜首为代表；无榜首时返回假，避免空清单误判为均衡。
     */
    fun topIsBalanced(items: List<RankedItem>): Boolean {
        val top = items.firstOrNull { it.isOk && it.rank == 1 } ?: return false
        return kotlin.math.abs(top.outputShare - top.ropeShare) <= 0.25
    }

    /**
     * 有效井次一句话：条数加平均综合分与档位，供注记列表直接落一行。
     */
    fun validText(stats: WeightStats): String {
        if (validCount(stats) <= 0) return "无有效井次"
        return "有效 ${stats.validCount} 井次，均综合分 %.3f（${scoreBand(stats)}）".format(
            stats.averageScore
        )
    }

    /**
     * 残缺条目占比人读写法：无总条目时返回"无条目"。
     */
    fun invalidText(stats: WeightStats): String {
        if (stats.total == 0) return "无条目"
        return "残误 ${stats.invalidCount} 条，占比 %.1f%%".format(stats.invalidRatio * 100.0)
    }
}
