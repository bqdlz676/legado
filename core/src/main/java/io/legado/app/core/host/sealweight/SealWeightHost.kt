package io.legado.app.core.host.sealweight

/**
 * 排序宿主：批次内归一化 → 双权重合成 → 稳定排序 → 截 TopK。
 * 纯函数、无外部状态；同一批次同一方案重复调用结果一致。非法入参回错误码与空表，不抛异常。
 */
object SealWeightHost {

    /** 归一化兜底：维度极差为 0 时全员记 0，表示该维度无区分度，不参与拉开差距。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 0.0
        return (value - min) / (max - min)
    }

    /**
     * 对一批线路排序。
     * K 值口径：k 小于 1 判 INVALID_K；k 大于线路数时取全部，不补空位、不报错。
     */
    fun rank(
        routes: List<WeightRoute>,
        scheme: WeightScheme,
        k: Int
    ): WeightResult {
        if (routes.isEmpty()) {
            return WeightResult(WeightErrorCode.EMPTY, scheme, emptyList(), emptyList())
        }
        for (route in routes) {
            if (!route.miles.isFinite() || !route.deadlineHours.isFinite()) {
                return fail(scheme, WeightErrorCode.NON_FINITE)
            }
            if (route.miles < 0.0) {
                return fail(scheme, WeightErrorCode.NEGATIVE_MILES)
            }
            if (route.deadlineHours < 0.0) {
                return fail(scheme, WeightErrorCode.NEGATIVE_DEADLINE)
            }
        }
        if (k < 1) {
            return fail(scheme, WeightErrorCode.INVALID_K)
        }

        val minMiles = routes.minOf { it.miles }
        val maxMiles = routes.maxOf { it.miles }
        val minDeadline = routes.minOf { it.deadlineHours }
        val maxDeadline = routes.maxOf { it.deadlineHours }

        val scored = routes.map { route ->
            val normMiles = normalize(route.miles, minMiles, maxMiles)
            val normDeadline = normalize(route.deadlineHours, minDeadline, maxDeadline)
            val distancePart = scheme.distanceWeight * normMiles
            val timePart = scheme.timeWeight * normDeadline
            val total = distancePart + timePart
            // 总分 0 表示两维都无区分度，两侧各记半，避免除零与偏向某一维。
            val distanceShare = if (total > 0.0) distancePart / total else 0.5
            val timeShare = if (total > 0.0) timePart / total else 0.5
            RankedRoute(
                rank = 0,
                routeId = route.routeId,
                score = total,
                contribution = WeightContribution(
                    distancePart = distancePart,
                    timePart = timePart,
                    totalScore = total,
                    distanceShare = distanceShare,
                    timeShare = timeShare
                )
            )
        }

        // 同分按 routeId 升序兜底，保证同批次重复排序结果逐位一致（稳定可复现）。
        val sorted = scored.sortedWith(compareBy({ it.score }, { it.routeId }))
        val ranked = sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
        val topK = ranked.take(k.coerceAtMost(ranked.size))

        return WeightResult(
            code = WeightErrorCode.OK,
            scheme = scheme,
            ranking = ranked,
            topK = topK
        )
    }

    /** 失败结果：ranking 与 topK 均为空表，调用方判 code 后再取列表。 */
    private fun fail(scheme: WeightScheme, code: WeightErrorCode): WeightResult = WeightResult(
        code = code,
        scheme = scheme,
        ranking = emptyList(),
        topK = emptyList()
    )

    /** 分数落档：按总分上界归入优先/可选/备选，供界面标签取用。 */
    fun bandOf(score: Double): ScoreBand = when {
        score <= ScoreBand.PREFERRED.upperBound -> ScoreBand.PREFERRED
        score <= ScoreBand.STANDARD.upperBound -> ScoreBand.STANDARD
        else -> ScoreBand.RESERVE
    }

    /** 权重自检：单维权重须在 0 到 1 之间，且两维权重之和为 1。 */
    fun schemeIsValid(scheme: WeightScheme): Boolean {
        val wd = scheme.distanceWeight
        val wt = scheme.timeWeight
        val inRange = wd in WeightLimits.MIN_WEIGHT..WeightLimits.MAX_WEIGHT &&
            wt in WeightLimits.MIN_WEIGHT..WeightLimits.MAX_WEIGHT
        return inRange && kotlin.math.abs(wd + wt - 1.0) <= 1e-9
    }

    /**
     * 同分组规模：返回与首名同分的线路条数。
     * 用于识别“榜首并列”，提示上层是否需要加赛维度打破平局。
     */
    fun topTieSize(ranking: List<RankedRoute>): Int {
        if (ranking.isEmpty()) return 0
        val top = ranking.first().score
        return ranking.count { it.score == top }
    }

    /** 单维排序：只按里程升序，供对照双权重结果时看纯程距名次。 */
    fun rankByMiles(routes: List<WeightRoute>): List<String> =
        routes.sortedWith(compareBy({ it.miles }, { it.routeId })).map { it.routeId }

    /** 单维排序：只按时限升序，供对照纯时限名次。 */
    fun rankByDeadline(routes: List<WeightRoute>): List<String> =
        routes.sortedWith(compareBy({ it.deadlineHours }, { it.routeId })).map { it.routeId }
}
