package io.legado.app.core.host.shieldweight

/**
 * shieldweight 批次统计：在一张排序板上汇总接受/拒绝、榜首、均分、极值与占比闭合。
 * 纯函数聚合，重复调用结果一致；空板返回全零板，不返 null。
 */
object ShieldWeightStats {

    /** 汇总入口：从排序板取合格表与被拒表，分别归集计数与分量。 */
    fun tally(board: WeightBoard): WeightStatsBoard {
        val accepted = board.ranked.size
        val rejected = board.rejected.size
        val rejectByReason = HashMap<RejectReason, Int>()
        // 拒绝原因字典逐条累加；空板时字典为空，由上层取默认值。
        for (entry in board.rejected) {
            rejectByReason[entry.reason] = (rejectByReason[entry.reason] ?: 0) + 1
        }
        // 均分与极值在合格表上算；空表均值与极值回落 NaN，不记零以免误读。
        val avgScore = if (accepted == 0) Double.NaN else board.ranked.sumOf { it.score } / accepted
        val maxScore = board.ranked.maxOfOrNull { it.score } ?: Double.NaN
        val minScore = board.ranked.minOfOrNull { it.score } ?: Double.NaN
        // 离散度：最高减最低；空板两个极值均 NaN，差也记 NaN。
        val scoreSpread = if (accepted == 0) Double.NaN else maxScore - minScore
        // 中位总分：按总分排序的表取上中位；表已降序，中位位置按原序下标换算。
        val medianScore = if (accepted == 0) Double.NaN else board.ranked[accepted / 2].score
        val scoreSum = board.ranked.sumOf { it.score }
        // 榜首占比：榜首总分占总分和；总分和为零时记零，避免除零。
        val topScoreShare = if (scoreSum <= 0.0) 0.0 else (board.ranked.firstOrNull()?.score ?: 0.0) / scoreSum
        val countShareSum = board.ranked.sumOf { it.countShare }
        val massShareSum = board.ranked.sumOf { it.massShare }
        val topId = board.ranked.firstOrNull()?.id

        return WeightStatsBoard(
            total = accepted + rejected,
            accepted = accepted,
            rejected = rejected,
            topId = topId,
            avgScore = avgScore,
            maxScore = maxScore,
            scoreSpread = scoreSpread,
            medianScore = medianScore,
            topScoreShare = topScoreShare,
            countShareSum = countShareSum,
            massShareSum = massShareSum,
            rejectByReason = rejectByReason
        )
    }

    /** 拒绝率：被拒条目占总数之比；总数为零返回 0，避免除零。 */
    fun rejectedRate(board: WeightStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.rejected.toDouble() / board.total
    }

    /** 片数占比是否闭合：合格表片数占比之和应趋近一；容忍浮点误差 1e-9。 */
    fun countShareClosed(board: WeightStatsBoard): Boolean {
        return board.accepted > 0 && kotlin.math.abs(board.countShareSum - 1.0) <= 1e-9
    }

    /** 重量占比是否闭合：口径与片数闭合一致，容忍同一浮点误差。 */
    fun massShareClosed(board: WeightStatsBoard): Boolean {
        return board.accepted > 0 && kotlin.math.abs(board.massShareSum - 1.0) <= 1e-9
    }

    /** 拒绝主因：计数最高的拒绝原因；无拒绝返回 null。 */
    fun dominantRejectReason(board: WeightStatsBoard): RejectReason? {
        var best: RejectReason? = null
        var bestCount = 0
        for ((reason, count) in board.rejectByReason) {
            if (count > bestCount) {
                best = reason
                bestCount = count
            }
        }
        return best
    }

    /** 是否干净批次：被拒数为零即记为干净；空板也算干净，便于上层直接放行。 */
    fun clean(board: WeightStatsBoard): Boolean {
        return board.rejected == 0
    }

    /** 被拒编号表：按原顺序返回被拒条目编号；空表返回空表，不返 null。 */
    fun rejectedIds(board: WeightStatsBoard, source: WeightBoard): List<String> {
        return source.rejected.map { it.item.id }
    }

    /** 是否头部集中：榜首总分占比超过零点五即记为头部集中；空板记为否。 */
    fun topHeavy(board: WeightStatsBoard): Boolean {
        return board.accepted > 0 && board.topScoreShare > 0.5
    }

    /** 两套占比闭合差：片数占比和与重量占比和之差的绝对值；用于核对两套口径是否同步闭合。 */
    fun balanceGap(board: WeightStatsBoard): Double {
        val gap = board.countShareSum - board.massShareSum
        return if (gap < 0.0) -gap else gap
    }

    /** 方案中文名：从排序板带出，避免上层再做方案到文案的映射。 */
    fun schemeLabel(board: WeightBoard): String {
        return board.scheme.label
    }
}
