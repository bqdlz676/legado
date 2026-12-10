package io.legado.app.core.a2.scrollx2

/**
 * 滚动只读统计快照。
 *
 * @param scrollCount 进入判定的滚动/惯性事件总数
 * @param settledCount 惯性自然停住次数
 * @param springBackCount 翻页回弹次数
 * @param invalidCount 参数非法次数
 * @param totalDistance 惯性衰减累计距离总账（单位与速度口径一致）
 */
data class ScrollStats(
    val scrollCount: Int,
    val settledCount: Int,
    val springBackCount: Int,
    val invalidCount: Int,
    val totalDistance: Double,
) {

    /** 平均滚动距离：分母只取事件总数；无事件时返 0，不除零。 */
    val avgDistance: Double
        get() = if (scrollCount == 0) 0.0 else totalDistance / scrollCount

    companion object {

        /** 空集归零快照：所有计数为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: ScrollStats = ScrollStats(
            scrollCount = 0,
            settledCount = 0,
            springBackCount = 0,
            invalidCount = 0,
            totalDistance = 0.0,
        )

        /** 由累加器装快照。 */
        fun snapshot(
            scrollCount: Int,
            settledCount: Int,
            springBackCount: Int,
            invalidCount: Int,
            totalDistance: Double,
        ): ScrollStats = ScrollStats(
            scrollCount = scrollCount,
            settledCount = settledCount,
            springBackCount = springBackCount,
            invalidCount = invalidCount,
            totalDistance = totalDistance,
        )
    }
}

/**
 * 滚动统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么惯性与翻页分两个入口入账：settled 来自惯性衰减，springBack 来自翻页判定，
 * 两条链路的非法参数口径不同；距离总账只随 settled 入账，回弹与非法不摊薄均值。
 */
class ScrollStatsRecorder {

    private var scrolls = 0
    private var settled = 0
    private var springBacks = 0
    private var invalids = 0
    private var distance = 0.0

    /** 记一次惯性衰减结果；settled 距离并入总账。 */
    fun addFling(outcome: FlingOutcome) {
        scrolls += 1
        when (outcome) {
            is FlingOutcome.Settled -> {
                settled += 1
                distance += outcome.distance
            }
            FlingOutcome.Invalid -> invalids += 1
        }
    }

    /** 记一次翻页判定结果；回弹与翻页不进距离账。 */
    fun addPage(outcome: PageOutcome) {
        scrolls += 1
        when (outcome) {
            PageOutcome.SpringBack -> springBacks += 1
            is PageOutcome.Flip -> Unit
            PageOutcome.Invalid -> invalids += 1
        }
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): ScrollStats = ScrollStats.snapshot(
        scrollCount = scrolls,
        settledCount = settled,
        springBackCount = springBacks,
        invalidCount = invalids,
        totalDistance = distance,
    )
}
