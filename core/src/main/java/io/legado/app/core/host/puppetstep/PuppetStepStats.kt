package io.legado.app.core.host.puppetstep

// 动幅档位汇总：统计一批落阶结果的档位分布、平均力度与压界数量。
// 汇总只认有效结果；失败样本计入无效数，不进入档位分布。

/** 汇总结果契约。counts 按档位索引对齐 PuppetStepAnchor.labels。 */
data class PuppetStepStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val counts: List<Int>,
    val averageRank: Double,
    val boundaryHits: Int,
    val weightedForce: Double,
    val dominantIndex: Int,
    val tierShares: Map<Int, Double>,
    val invalidCodes: Map<Int, Int>
) {
    /** 有效占比：复盘页面用它判断这批记谱是否可用于动作分析。 */
    val validRatio: Double
        get() = if (total <= 0) 0.0 else validCount.toDouble() / total

    /** 指定档位数量：越界档位返回零，调用方不用自己判索引。 */
    fun countOf(index: Int): Int {
        return if (index >= 0 && index < counts.size) counts[index] else 0
    }
}

/** 汇总计算器。无状态纯函数。 */
class PuppetStepStatsCalculator {

    /** 主汇总入口。空清单返回全零汇总；
     *  适用条件：传入列表为 Host.classifyAll 的同序结果。 */
    fun summarize(outcomes: List<PuppetStepOutcome>): PuppetStepStats {
        val total = outcomes.size
        if (total == 0) {
            return emptyStats()
        }

        var valid = 0
        var invalid = 0
        var boundaryHits = 0
        var rankSum = 0.0
        var forceSum = 0.0
        val invalidCodes = HashMap<Int, Int>()
        val counts = ArrayList<Int>(PuppetStepAnchor.labels.size)
        for (i in PuppetStepAnchor.labels.indices) {
            counts.add(0)
        }

        for (outcome in outcomes) {
            if (outcome.isValid) {
                valid += 1
                counts[outcome.tierIndex] = counts[outcome.tierIndex] + 1
                rankSum += outcome.tierIndex.toDouble()
                forceSum += outcome.weight.toDouble()
                if (outcome.boundaryHit) {
                    boundaryHits += 1
                }
            } else {
                invalid += 1
                invalidCodes[outcome.errorCode] = (invalidCodes[outcome.errorCode] ?: 0) + 1
            }
        }

        val averageRank = if (valid <= 0) 0.0 else rankSum / valid
        val weightedForce = if (valid <= 0) 0.0 else forceSum / valid
        // 主导档位取计数最大的一档；并列时取序号小的一档，保证结果确定。
        val dominantIndex = dominant(counts)
        // 各档占比以有效样本为分母；无有效样本时各档占比记零。
        val tierShares = HashMap<Int, Double>()
        for (i in counts.indices) {
            tierShares[i] = if (valid <= 0) 0.0 else counts[i].toDouble() / valid
        }
        return PuppetStepStats(
            total = total,
            validCount = valid,
            invalidCount = invalid,
            counts = counts,
            averageRank = averageRank,
            boundaryHits = boundaryHits,
            weightedForce = weightedForce,
            dominantIndex = dominantIndex,
            tierShares = tierShares,
            invalidCodes = invalidCodes
        )
    }

    /** 主导档计算：计数最大者优先；并列取序号小者，避免并列时结果漂移。 */
    private fun dominant(counts: List<Int>): Int {
        var best = -1
        var bestCount = -1
        for (i in counts.indices) {
            if (counts[i] > bestCount) {
                bestCount = counts[i]
                best = i
            }
        }
        return best
    }

    /** 空清单兜底：五档计数全零，平均力度记零。 */
    private fun emptyStats(): PuppetStepStats {
        val zeros = ArrayList<Int>(PuppetStepAnchor.labels.size)
        for (i in PuppetStepAnchor.labels.indices) {
            zeros.add(0)
        }
        val shares = HashMap<Int, Double>()
        for (i in zeros.indices) {
            shares[i] = 0.0
        }
        return PuppetStepStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            counts = zeros,
            averageRank = 0.0,
            boundaryHits = 0,
            weightedForce = 0.0,
            dominantIndex = -1,
            tierShares = shares,
            invalidCodes = emptyMap()
        )
    }
}
