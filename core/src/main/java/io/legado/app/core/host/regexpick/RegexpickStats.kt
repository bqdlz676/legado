package io.legado.app.core.host.regexpick

/**
 * 候选打分只读累计统计：排序轮次、进入候选数、全不命中轮次、编译失败候选数、
 * 出榜首轮次。
 *
 * @property rankings 进入打分排序的轮次。
 * @property candidates 累计参与打分的候选条数。
 * @property allMiss 全部候选零命中的轮次。
 * @property invalid 编译失败被剔除的候选条数。
 * @property winners 产出榜首的轮次。
 */
data class RegexpickStats(
    val rankings: Long,
    val candidates: Long,
    val allMiss: Long,
    val invalid: Long,
    val winners: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: RegexpickStats = RegexpickStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "rankings" to rankings,
        "candidates" to candidates,
        "allMiss" to allMiss,
        "invalid" to invalid,
        "winners" to winners,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class RegexpickStatsRecorder {

    private var rankings = 0L
    private var candidates = 0L
    private var allMiss = 0L
    private var invalid = 0L
    private var winners = 0L

    /** 登记一轮排序进入。 */
    fun recordRanking() {
        rankings++
    }

    /** 登记一条候选进入。 */
    fun recordCandidate() {
        candidates++
    }

    /** 登记一轮全不命中。 */
    fun recordAllMiss() {
        allMiss++
    }

    /** 登记一条编译失败候选。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一轮产出榜首。 */
    fun recordWinner() {
        winners++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RegexpickStats = RegexpickStats(rankings, candidates, allMiss, invalid, winners)
}
