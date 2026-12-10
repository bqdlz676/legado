package io.legado.app.core.host.sundialstep

/**
 * 辰刻分阶 Host：负责周期与边界校验、五阶落定、边界归属标记。
 * 校验失败返回错误码结果，不抛异常；边界归属口径见 StepOwnership。
 */
class StepHost {

    /**
     * 单时刻落阶。
     * 适用条件：boundaries 为合法四道递增边界；时刻相对周期取值。
     * 归属写死：等于某道边界归入高阶（后一更），理由见 StepOwnership.REASON。
     */
    fun classify(moment: Double, cycle: Double, boundaries: StepBoundaries): StepResult {
        // 周期先于一切校验：周期非法时边界比例与区间都没有意义。
        if (!StepGuard.validCycle(cycle)) {
            return fail(StepCode.ERR_CYCLE, cycle)
        }

        // 边界表其次：严格递增且不贴周期端点，否则五段切分不成立。
        if (!StepGuard.validBoundaries(boundaries, cycle)) {
            return fail(StepCode.ERR_BOUNDARIES, cycle)
        }

        // 时刻有限性排查：NaN/无穷不能进入大小比较。
        if (!moment.isFinite()) {
            return fail(StepCode.ERR_MOMENT_NON_FINITE, cycle)
        }

        // 区间越界排查：半开区间 [0, cycle)，等于 cycle 不算合法时刻。
        if (!StepGuard.validMoment(moment, cycle)) {
            return fail(StepCode.ERR_MOMENT_OOR, cycle)
        }

        // 逐级比较：先命中低阶即返回；等于边界时不命中前段，自然落入高阶，归属口径一致。
        val rank = when {
            moment < boundaries.b1 -> StepRank.FIRST
            moment < boundaries.b2 -> StepRank.SECOND
            moment < boundaries.b3 -> StepRank.THIRD
            moment < boundaries.b4 -> StepRank.FOURTH
            else -> StepRank.FIFTH
        }

        // 边界命中判定：与四道边界任一严格相等即记为压界，供统计归属命中次数。
        val onBoundary = moment == boundaries.b1 || moment == boundaries.b2 ||
            moment == boundaries.b3 || moment == boundaries.b4

        val (lower, upper) = boundsOf(rank, boundaries, cycle)
        return StepResult(
            code = StepCode.OK,
            rank = rank,
            index = rank.index,
            lowerBound = lower,
            upperBound = upper,
            onBoundary = onBoundary,
            cycle = cycle
        )
    }

    /** 批量落阶：逐条复用单条判定；某条失败不影响其余条目，结果按原序返回。 */
    fun classifyAll(
        moments: List<Double>,
        cycle: Double,
        boundaries: StepBoundaries
    ): List<StepResult> {
        val out = ArrayList<StepResult>(moments.size)
        for (m in moments) {
            out.add(classify(m, cycle, boundaries))
        }
        return out
    }

    /**
     * 找距时刻最近的一道边界。
     * 适用条件：边界表已合法；返回 (距离, 边界值)，距离取绝对值，便于注记临近更线的程度。
     */
    fun nearestBoundary(
        moment: Double,
        boundaries: StepBoundaries
    ): Pair<Double, Double> {
        if (!moment.isFinite()) return 0.0 to 0.0
        val candidates = listOf(boundaries.b1, boundaries.b2, boundaries.b3, boundaries.b4)
        var bestDistance = Double.POSITIVE_INFINITY
        var bestValue = 0.0
        for (b in candidates) {
            val distance = kotlin.math.abs(moment - b)
            if (distance < bestDistance) {
                bestDistance = distance
                bestValue = b
            }
        }
        return bestDistance to bestValue
    }

    /** 取阶对应区间上下界；FIRST 下界为 0，FIFTH 上界为周期，中间阶接相邻边界。 */
    private fun boundsOf(rank: StepRank, b: StepBoundaries, cycle: Double): Pair<Double, Double> =
        when (rank) {
            StepRank.FIRST -> 0.0 to b.b1
            StepRank.SECOND -> b.b1 to b.b2
            StepRank.THIRD -> b.b2 to b.b3
            StepRank.FOURTH -> b.b3 to b.b4
            StepRank.FIFTH -> b.b4 to cycle
        }

    /** 失败结果装配：阶次回退 FIRST、上下界零值，保证调用方拿到确定对象。 */
    private fun fail(code: StepCode, cycle: Double): StepResult = StepResult(
        code = code,
        rank = StepRank.FIRST,
        index = StepRank.FIRST.index,
        lowerBound = 0.0,
        upperBound = 0.0,
        onBoundary = false,
        cycle = if (cycle.isFinite()) cycle else 0.0
    )
}
