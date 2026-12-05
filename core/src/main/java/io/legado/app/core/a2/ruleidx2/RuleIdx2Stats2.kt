package io.legado.app.core.a2.ruleidx2

/**
 * ruleidx2 统计画像只读快照。
 *
 * 为什么用不可变快照：索引链路可能被上层反复查询，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param entryCount 累计入表有效条目数
 * @param queryCount 条件查询次数
 * @param matchCount 累计命中条目数
 * @param winnerCount 累计入选胜者数
 * @param assumedCount 推定态次数（未破平平局）
 * @param clampedCount 钳制态次数（优先级越界 / 回执含钳制条目）
 * @param invalidCount 非法态次数（空条件 / 非法条目剔除）
 */
data class RuleIdx2Stats2(
    val rounds: Long,
    val entryCount: Long,
    val queryCount: Long,
    val matchCount: Long,
    val winnerCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: RuleIdx2Stats2 = RuleIdx2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：建表 / 查询回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；倒排建表与仲裁次序归 [RuleIndex2]。
 */
class RuleIdx2Stats2Recorder {

    private var rounds = 0L
    private var entryCount = 0L
    private var queryCount = 0L
    private var matchCount = 0L
    private var winnerCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    /** 上报一次建表对账回执。 */
    fun recordBuild(build: RuleBuild2) {
        rounds++
        entryCount += build.valid
        invalid += build.invalid
        clamped += build.clamped
    }

    /** 上报一次仲裁回执。 */
    fun recordVerdict(verdict: RuleVerdict2) {
        rounds++
        queryCount++
        matchCount += verdict.matches.size
        winnerCount += verdict.winners.size
        when (verdict.mark) {
            RuleMark2.ASSUMED -> assumed++
            RuleMark2.CLAMPED -> clamped++
            RuleMark2.INVALID -> invalid++
            RuleMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RuleIdx2Stats2 =
        RuleIdx2Stats2(
            rounds = rounds,
            entryCount = entryCount,
            queryCount = queryCount,
            matchCount = matchCount,
            winnerCount = winnerCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
