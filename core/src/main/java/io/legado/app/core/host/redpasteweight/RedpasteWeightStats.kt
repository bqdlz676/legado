package io.legado.app.core.host.redpasteweight

/**
 * 双权重排序统计件：累计比选批次、条目数、方案分流与最近一次总分快照。
 * 为什么用 data class：统计件只做值携带，equals/hashCode 交给编译器，禁止手写。
 * 空态用 NaN 作为缺省总分哨兵，而不是 null，保证字段永不悬空。
 */
data class RedpasteWeightStats(
    val totalRank: Int,
    val entryCount: Int,
    val rejectedCount: Int,
    val balanceFirstCount: Int,
    val effortFirstCount: Int,
    val sumScore: Double,
    val lastScheme: WeightScheme?,
    val top1Id: String?,
    val lastScore: Double,
    val lastRejectedCode: WeightErrorCode?
) {

    /** 批次成功率：分母为总批次；totalRank 为 0 时直接返回 0，避免除零。 */
    fun rankRate(): Double {
        if (totalRank <= 0) return 0.0
        return (totalRank - rejectedCount).toDouble() / totalRank.toDouble()
    }

    /** 条目平均总分：按累计条目均摊；无条目记录时返回 NaN 哨兵。 */
    fun averageScore(): Double {
        if (entryCount <= 0) return Double.NaN
        return sumScore / entryCount.toDouble()
    }

    /** 拒绝率：与成功率互补，口径同为 totalRank 作分母。 */
    fun rejectedRate(): Double {
        if (totalRank <= 0) return 0.0
        return rejectedCount.toDouble() / totalRank.toDouble()
    }

    /** 均衡优先方案占比：分母为总批次，供看板看方案倾向。 */
    fun balanceFirstRate(): Double {
        if (totalRank <= 0) return 0.0
        return balanceFirstCount.toDouble() / totalRank.toDouble()
    }

    /** 是否已有头名记录：空统计时头名缺省，调用方据此决定是否展示榜首。 */
    fun hasTop1(): Boolean = top1Id != null

    /** 快照自身：统计件不可变，对外返回当前值副本。 */
    fun snapshot(): RedpasteWeightStats = this

    companion object {

        /** 空统计：零计数，总分用 NaN 哨兵，方案与头名缺省。 */
        val Empty = RedpasteWeightStats(
            totalRank = 0,
            entryCount = 0,
            rejectedCount = 0,
            balanceFirstCount = 0,
            effortFirstCount = 0,
            sumScore = 0.0,
            lastScheme = null,
            top1Id = null,
            lastScore = Double.NaN,
            lastRejectedCode = null
        )

        /**
         * 按一次排序结果累计出新统计。
         * 为什么返回新对象而不是就地改：保持统计件值语义，回放与比对时不会串改历史。
         */
        fun record(prev: RedpasteWeightStats, result: WeightResult): RedpasteWeightStats {
            return when (result) {
                is WeightResult.Ranked -> {
                    val top1 = result.entries.firstOrNull()
                    val scoreSum = result.entries.sumOf { it.score }
                    val (balanceFirst, effortFirst) = schemeSplit(prev, result.scheme)
                    RedpasteWeightStats(
                        totalRank = prev.totalRank + 1,
                        entryCount = prev.entryCount + result.entries.size,
                        rejectedCount = prev.rejectedCount,
                        balanceFirstCount = balanceFirst,
                        effortFirstCount = effortFirst,
                        sumScore = prev.sumScore + scoreSum,
                        lastScheme = result.scheme,
                        top1Id = top1?.id,
                        lastScore = top1?.score ?: Double.NaN,
                        lastRejectedCode = null
                    )
                }
                is WeightResult.Rejected -> RedpasteWeightStats(
                    totalRank = prev.totalRank + 1,
                    entryCount = prev.entryCount,
                    rejectedCount = prev.rejectedCount + 1,
                    balanceFirstCount = prev.balanceFirstCount,
                    effortFirstCount = prev.effortFirstCount,
                    sumScore = prev.sumScore,
                    lastScheme = prev.lastScheme,
                    top1Id = prev.top1Id,
                    lastScore = prev.lastScore,
                    lastRejectedCode = result.code
                )
            }
        }

        /** 方案分流内部载体：两套方案各累计一桶。 */
        private fun schemeSplit(
            prev: RedpasteWeightStats,
            scheme: WeightScheme
        ): Pair<Int, Int> {
            return when (scheme) {
                WeightScheme.BALANCE_FIRST ->
                    Pair(prev.balanceFirstCount + 1, prev.effortFirstCount)
                WeightScheme.EFFORT_FIRST ->
                    Pair(prev.balanceFirstCount, prev.effortFirstCount + 1)
            }
        }
    }
}
