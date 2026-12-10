package io.legado.app.core.host.reviewscore

/**
 * 评分聚合迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 均值 meanX10 = sum*10 / count 向下取整，空序列为 0，不除零（判据①）；
 * - 分布桶 buckets[star-1] 累计，五桶长度恒定（判据②）；
 * - 星级 <1 或 >5 剔出聚合，记 invalid（判据③）；
 * - count / sum 只随有效条目变化，与桶计数对账一致（判据④）；
 * - Reset 清空聚合，累计统计保留（判据⑤）；
 * - 四态 Ready / Degraded(有越界) / Empty(无有效星级) / Failed（判据⑥）。
 *
 * 边界兜底：空批次不报错；越界条目不进桶、不进和。
 *
 * 收口取舍：均值放大 10 倍取整数并向下取整，是为了避开浮点比较在单测与面板口径间的抖动；
 * 越界星级剔出聚合但单独记 invalid，让分布桶只反映有效评价，空批次与空序列都回落零聚合、不除零。
 */
class ReviewscoreHost {

    /** 当前聚合快照（不可变，外部只读）。 */
    var state: ScoreAggregate = ScoreAggregate.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReviewscoreStage = ReviewscoreStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScoreMark = ScoreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReviewscoreStats = ReviewscoreStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReviewscoreEvent): ScoreAggregate {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = ScoreMark.PLAIN
        return when (event) {
            is ReviewscoreEvent.AddStar -> onAddStar(event.star)
            is ReviewscoreEvent.AddAll -> onAddAll(event.stars)
            ReviewscoreEvent.Reset -> onReset()
        }
    }

    private fun onAddStar(star: Int): ScoreAggregate {
        if (!inRange(star)) {
            lastMark = ScoreMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = deriveStage()
            return state
        }
        accept(star)
        lastMark = ScoreMark.PLAIN
        stage = deriveStage()
        return state
    }

    private fun onAddAll(stars: List<Int>): ScoreAggregate {
        stats = stats.copy(batchCount = stats.batchCount + 1)
        var anyInvalid = false
        var anyValid = false
        for (star in stars) {
            if (!inRange(star)) {
                anyInvalid = true
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
            } else {
                anyValid = true
                accept(star)
            }
        }
        lastMark = when {
            anyInvalid && anyValid -> ScoreMark.MIXED
            anyInvalid -> ScoreMark.INVALID
            else -> ScoreMark.PLAIN
        }
        stage = deriveStage()
        return state
    }

    private fun onReset(): ScoreAggregate {
        state = ScoreAggregate.Empty
        lastMark = ScoreMark.RESET
        stats = stats.copy(resetCount = stats.resetCount + 1)
        stage = ReviewscoreStage.Empty
        return state
    }

    /** 星级合法域：1–5 闭区间。 */
    private fun inRange(star: Int): Boolean = star >= 1 && star <= 5

    /** 接受一条有效星级：累计计数、求和、进桶并重算均值。 */
    private fun accept(star: Int) {
        val buckets = state.buckets.toMutableList()
        buckets[star - 1] = buckets[star - 1] + 1
        val count = state.count + 1
        val sum = state.sum + star
        state = ScoreAggregate(
            count = count,
            sum = sum,
            meanX10 = meanOf(sum, count),
            buckets = buckets.toList(),
        )
        stats = stats.copy(acceptedCount = stats.acceptedCount + 1)
    }

    /** 均值放大 10 倍整数：空序列返回 0，避免除零；否则向下取整。 */
    private fun meanOf(sum: Int, count: Int): Int {
        if (count == 0) return 0
        return sum * 10 / count
    }

    private fun deriveStage(): ReviewscoreStage {
        if (state.count == 0) return ReviewscoreStage.Empty
        if (stats.invalidCount > 0) return ReviewscoreStage.Degraded
        return ReviewscoreStage.Ready
    }
}
