package io.legado.app.core.host.ashglazeweight

// Host 是双权重打分排序的执行层：校验 → 归一化 → 加权打分 → 贡献分解 → 降序排定名次 → 切 TopK。
// 为什么按量纲边界归一而不是批内 min-max：跨批选样需要同一把尺子，批内归一在每批高低样不同时
// 会改变样间相对位置；边界归一保证分数口径跨批可比。
// 适用条件：纯函数；非法样剔除出排序但计数留档；全程不抛异常、不除零。

/** 双权重排序执行入口。 */
class AshGlazeWeightHost {

    /**
     * 整批评分。
     * @param k TopK 条数；负值按 0 处理，超过样数按合法样总数截断。
     */
    fun rank(samples: List<AshGlazeWeightSample>, scheme: WeightScheme, k: Int): AshGlazeWeightReport {
        val valid = samples.filter { isValid(it) }
        val invalidCount = samples.size - valid.size

        val scored = valid.map { sample ->
            val dn = normalizeDepth(sample.colorDepth)
            val yn = normalizeYield(sample.yieldRate)
            val score = scheme.colorWeight * dn + scheme.yieldWeight * yn
            val shares = splitShares(scheme, dn, yn, score)
            AshGlazeWeightScore(
                sampleId = sample.sampleId,
                totalScore = round2(score),
                colorShare = round2(shares.first),
                yieldShare = round2(shares.second),
                rank = 0
            )
        }

        // 降序打分；平票按编号升序破平，保证同批重复排序结果稳定（幂等）。
        val ordered = scored.sortedWith(
            compareByDescending<AshGlazeWeightScore> { it.totalScore }
                .thenBy { it.sampleId }
        )
        val ranked = ordered.mapIndexed { index, item ->
            item.copy(rank = index + 1)
        }

        val safeK = when {
            k < 0 -> 0
            k > ranked.size -> ranked.size
            else -> k
        }
        val topK = ranked.take(safeK)

        return AshGlazeWeightReport(
            scheme = scheme,
            scores = ranked,
            topK = topK,
            invalidCount = invalidCount
        )
    }

    /** 便捷重载：只出均衡方案全量排序，不取 TopK。 */
    fun rankBalanced(samples: List<AshGlazeWeightSample>): AshGlazeWeightReport {
        return rank(samples, WeightScheme.BALANCED, samples.size)
    }

    /** 双方案名次对照：同一样片在均衡与呈色优先两套口径下的名次与漂移。 */
    fun compareSchemes(samples: List<AshGlazeWeightSample>): List<AshGlazeRankDiff> {
        val balanced = rank(samples, WeightScheme.BALANCED, samples.size)
        val colorFirst = rank(samples, WeightScheme.COLOR_FIRST, samples.size)
        val balancedRank = balanced.scores.associate { it.sampleId to it.rank }
        val colorRank = colorFirst.scores.associate { it.sampleId to it.rank }
        return balancedRank.keys.map { id ->
            val r1 = balancedRank.getValue(id)
            val r2 = colorRank.getValue(id)
            AshGlazeRankDiff(id, r1, r2, kotlin.math.abs(r1 - r2))
        }.sortedBy { it.sampleId }
    }

    /** 榜首样编号；报告为空返回 null，非法样不进榜故不会出现在榜首。 */
    fun winner(report: AshGlazeWeightReport): String? {
        return report.topK.firstOrNull()?.sampleId
    }

    /** 总分落评级：从 A 档往下比，命中即归；阈值与枚举 lowerBound 一致。 */
    fun gradeOf(score: Double): AshGlazeGrade {
        return when {
            score >= AshGlazeGrade.A.lowerBound -> AshGlazeGrade.A
            score >= AshGlazeGrade.B.lowerBound -> AshGlazeGrade.B
            score >= AshGlazeGrade.C.lowerBound -> AshGlazeGrade.C
            else -> AshGlazeGrade.D
        }
    }

    /** 入选样片：评级 A / B 视为可进入下一轮配样；C / D 留档不推荐。 */
    fun eligibleSamples(report: AshGlazeWeightReport): List<AshGlazeWeightScore> {
        return report.scores.filter {
            val grade = gradeOf(it.totalScore)
            grade == AshGlazeGrade.A || grade == AshGlazeGrade.B
        }
    }

    /** 某样与榜首的总分差；样片不在榜或报告为空返回 null。 */
    fun scoreGapToLeader(report: AshGlazeWeightReport, sampleId: String): Double? {
        if (report.scores.isEmpty()) return null
        val target = report.scores.firstOrNull { it.sampleId == sampleId } ?: return null
        val leader = report.scores.maxOf { it.totalScore }
        return round2(leader - target.totalScore)
    }

    /**
     * 合法性判定：两项均非 NaN 且落在各自闭区间。
     * 为什么负数与越界一并判非法：成色率为负在物理上不成立，深度越界说明记录有误，
     * 都不应参与加权；剔除比钳进边界更诚实，避免错误记录影响排名。
     */
    private fun isValid(sample: AshGlazeWeightSample): Boolean {
        if (sample.sampleId.isBlank()) return false
        if (sample.colorDepth.isNaN() || sample.yieldRate.isNaN()) return false
        val depthOk = sample.colorDepth >= AshGlazeWeightBounds.DEPTH_MIN &&
            sample.colorDepth <= AshGlazeWeightBounds.DEPTH_MAX
        val yieldOk = sample.yieldRate >= AshGlazeWeightBounds.YIELD_MIN &&
            sample.yieldRate <= AshGlazeWeightBounds.YIELD_MAX
        return depthOk && yieldOk
    }

    /** 深度归一到 0–1：除以满量程 100；量程常量不为零，守卫仅防日后改常量误除零。 */
    private fun normalizeDepth(depth: Double): Double {
        val span = AshGlazeWeightBounds.DEPTH_MAX - AshGlazeWeightBounds.DEPTH_MIN
        if (span <= 0.0) return 0.5
        return (depth - AshGlazeWeightBounds.DEPTH_MIN) / span
    }

    /** 成色率归一：本身就是 0–1，钳一次防浮点越界，不改量纲。 */
    private fun normalizeYield(yield: Double): Double {
        return yield.coerceIn(AshGlazeWeightBounds.YIELD_MIN, AshGlazeWeightBounds.YIELD_MAX)
    }

    /**
     * 贡献分解：呈色段占比 = 权重×归一深度 / 总分；成色段占比为余量。
     * 总分守卫为零（两项归一都为 0）时按 0.5/0.5 平摊，避免 0/0；此时样本就在榜尾，
     * 分解占比只作留档，不影响名次。
     */
    private fun splitShares(
        scheme: WeightScheme,
        dn: Double,
        yn: Double,
        score: Double
    ): Pair<Double, Double> {
        if (score <= 0.0) return 0.5 to 0.5
        val colorShare = (scheme.colorWeight * dn) / score
        val yieldShare = 1.0 - colorShare
        return colorShare.coerceIn(0.0, 1.0) to yieldShare.coerceIn(0.0, 1.0)
    }

    private fun round2(value: Double): Double {
        return kotlin.math.round(value * 100.0) / 100.0
    }
}
