package io.legado.app.core.host.helmetstep

/**
 * helmetstep 批次统计：对一组评分跑 Host，汇总落阶分布、阶序中位数、边界命中与失败码。
 * 纯函数聚合，重复调用结果一致；空列表返回全零板，不返 null。
 */
object HelmetStepStats {

    /**
     * 汇总入口：逐项 classify，成功项计入分布与有序样本，失败项只记错误码。
     * 成功与失败分桶归集，避免失败样本挤占阶位计数，分布表可直接对照落阶口径复核。
     */
    fun tally(scores: List<Double>): HelmetStepStatsBoard {
        val distribution = HashMap<HelmetStepTier, Int>()
        // 五阶计数先初始化为零，避免空态下字典缺键导致上层取数判空。
        for (tier in HelmetStepHost.allTiers()) {
            distribution[tier] = 0
        }
        val failByCode = HashMap<HelmetStepErrorCode, Int>()
        val ordered = ArrayList<HelmetStepOutcome>()
        var okCount = 0
        var failCount = 0
        var boundaryHits = 0

        // 逐项走 Host；Host 不抛异常，循环内无需兜底 try。
        for (score in scores) {
            when (val result = HelmetStepHost.classify(score)) {
                is HelmetStepResult.Ok -> {
                    okCount += 1
                    val outcome = result.outcome
                    distribution[outcome.tier] = (distribution[outcome.tier] ?: 0) + 1
                    ordered.add(outcome)
                    // 边界命中单独计数，便于核对等值归属是否被正确落阶。
                    if (outcome.onBoundary) {
                        boundaryHits += 1
                    }
                }
                is HelmetStepResult.Fail -> {
                    failCount += 1
                    val code = result.failure.code
                    failByCode[code] = (failByCode[code] ?: 0) + 1
                }
            }
        }

        // 有序样本按评分升序排，供中位数落阶；排序只看评分，不看阶位编号。
        ordered.sortBy { it.score }
        // 中位数取上中位：样本数为偶时落右半首项；口径写死，避免奇偶两可。
        val medianTier = if (ordered.isEmpty()) null else ordered[ordered.size / 2].tier
        // 首尾覆盖阶：在分布表里按编号找计数非零的最低/最高阶，空批次两侧均为 null。
        val weakest = lowestCovered(distribution)
        val strongest = highestCovered(distribution)
        // 跨度：最高阶编号减最低阶编号；空批次记 -1 哨兵，避免与单阶跨度零混淆。
        val coverageSpan = if (weakest == null || strongest == null) -1 else strongest.index - weakest.index

        return HelmetStepStatsBoard(
            total = scores.size,
            okCount = okCount,
            failCount = failCount,
            distribution = distribution,
            medianTier = medianTier,
            boundaryHits = boundaryHits,
            weakest = weakest,
            strongest = strongest,
            coverageSpan = coverageSpan,
            failByCode = failByCode
        )
    }

    /** 最低覆盖阶：遍历全部阶位，首个计数大于零者；全空返回 null。 */
    private fun lowestCovered(distribution: Map<HelmetStepTier, Int>): HelmetStepTier? {
        for (tier in HelmetStepHost.allTiers()) {
            if ((distribution[tier] ?: 0) > 0) return tier
        }
        return null
    }

    /** 最高覆盖阶：按阶序逆序遍历，首个计数大于零者；与 lowestCovered 成对。 */
    private fun highestCovered(distribution: Map<HelmetStepTier, Int>): HelmetStepTier? {
        val all = HelmetStepHost.allTiers().reversed()
        for (tier in all) {
            if ((distribution[tier] ?: 0) > 0) return tier
        }
        return null
    }

    /** 主导阶：成功项中计数最高的阶；无成功项返回 null，由上层决定展示文案。 */
    fun dominantTier(board: HelmetStepStatsBoard): HelmetStepTier? {
        var best: HelmetStepTier? = null
        var bestCount = 0
        for ((tier, count) in board.distribution) {
            if (count > bestCount) {
                best = tier
                bestCount = count
            }
        }
        return best
    }

    /** 阶位占比：指定阶成功项占批次总数之比；总数为零返回 0，避免除零。 */
    fun tierShare(board: HelmetStepStatsBoard, tier: HelmetStepTier): Double {
        if (board.total == 0) return 0.0
        val count = board.distribution[tier] ?: 0
        return count.toDouble() / board.total
    }

    /** 是否零失败：失败计数为零即记为干净批次；空批次也算干净。 */
    fun failureFree(board: HelmetStepStatsBoard): Boolean {
        return board.failCount == 0
    }

    /** 失败主因：返回计数最高的错误码；无失败项返回 null。 */
    fun dominantFailure(board: HelmetStepStatsBoard): HelmetStepErrorCode? {
        var best: HelmetStepErrorCode? = null
        var bestCount = 0
        for ((code, count) in board.failByCode) {
            if (count > bestCount) {
                best = code
                bestCount = count
            }
        }
        return best
    }

    /** 成功率：成功项占总数之比；空列表返回 0，避免除零。 */
    fun okRate(board: HelmetStepStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.okCount.toDouble() / board.total
    }

    /** 边界命中率：压边界样本占成功项之比；成功为零返回 0。 */
    fun boundaryRatio(board: HelmetStepStatsBoard): Double {
        if (board.okCount == 0) return 0.0
        return board.boundaryHits.toDouble() / board.okCount
    }

    /** 失败率：失败项占总数之比；空列表返回 0，与成功率互补。 */
    fun failRate(board: HelmetStepStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.failCount.toDouble() / board.total
    }

    /** 在场阶位：按阶序返回计数大于零的阶；空批次返回空表，不返 null。 */
    fun presentTiers(board: HelmetStepStatsBoard): List<HelmetStepTier> {
        val present = ArrayList<HelmetStepTier>()
        for (tier in HelmetStepHost.allTiers()) {
            if ((board.distribution[tier] ?: 0) > 0) present.add(tier)
        }
        return present
    }

    /** 缺席阶位：按阶序返回计数为零的阶；与在场阶位互补，供覆盖完整性核对。 */
    fun absentTiers(board: HelmetStepStatsBoard): List<HelmetStepTier> {
        val absent = ArrayList<HelmetStepTier>()
        for (tier in HelmetStepHost.allTiers()) {
            if ((board.distribution[tier] ?: 0) == 0) absent.add(tier)
        }
        return absent
    }

    /** 是否单阶批次：跨度为零即只落在同一阶；空批次不算单阶，返回假。 */
    fun isSingleTier(board: HelmetStepStatsBoard): Boolean {
        return board.okCount > 0 && board.coverageSpan == 0
    }
}
