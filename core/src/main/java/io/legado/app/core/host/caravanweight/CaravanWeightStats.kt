package io.legado.app.core.host.caravanweight

// 统计画像件：按方案与状态位累计排序轮次；data class 不手写 copy/equals/hashCode。
// 适用条件：累计只在单进程实例内进行，跨轮对账以 snapshot() 不可变快照为准。

/** 排序画像：方案分桶、状态分桶与 TopK 条数并列，供上层看排序结构。 */
data class CaravanWeightStats(
    val rounds: Int,
    val rankedCount: Int,
    val topKCount: Int,
    val balancedCount: Int,
    val teaFirstCount: Int,
    val emptyCount: Int,
    val invalidCount: Int,
) {
    companion object {
        // 空基线：未发生任何排序时的回执，避免上层拿到 null 或半初始化对象。
        val Empty: CaravanWeightStats = CaravanWeightStats(0, 0, 0, 0, 0, 0, 0)
    }

    // 方案合计：均衡与茶量优先应等于 rounds，供快照自洽校验。
    fun schemeTotal(): Int = balancedCount + teaFirstCount

    // 有效轮次：PLAIN 与 EMPTY 都属可收口批次；INVALID 才是全批不可用。
    fun usableRounds(): Int = rounds - invalidCount

    // 摘要串：固定分段计数，供注记落纸；不依赖平台格式化器。
    fun summarize(): String =
        "轮次 $rounds｜排序 $rankedCount｜TopK $topKCount｜空态 $emptyCount｜废单 $invalidCount"

    // 各桶直取：供上层按方案或状态读计数，不必展开数据类字段表。
    fun balancedRounds(): Int = balancedCount
    fun teaFirstRounds(): Int = teaFirstCount
    fun emptyRounds(): Int = emptyCount
    fun invalidRounds(): Int = invalidCount

    // 榜内条次均值：TopK 总条数 / 排序轮次；轮次为 0 回 0，避免除零。
    fun averageTopK(): Double =
        if (rounds > 0) topKCount.toDouble() / rounds.toDouble() else 0.0
}

/** 累加器：私有可变计数，对外只出不可变快照；重复 snapshot 不改变累计值。 */
class CaravanWeightStatsRecorder {
    private var rounds = 0
    private var ranked = 0
    private var topK = 0
    private var balanced = 0
    private var teaFirst = 0
    private var empty = 0
    private var invalid = 0

    // 单条回执入账：先按方案入方案桶，再按状态位入空态 / 废单桶，TopK 条数另计。
    fun record(report: WeightReport) {
        rounds += 1
        topK += report.top.size
        when (report.scheme) {
            WeightScheme.BALANCED -> balanced += 1
            WeightScheme.TEA_FIRST -> teaFirst += 1
        }
        when (report.mark) {
            WeightMark.PLAIN -> ranked += 1
            WeightMark.EMPTY -> empty += 1
            WeightMark.INVALID -> invalid += 1
        }
    }

    // 快照：逐字段拷贝当前计数；后续 record 不回溯改动已发出的快照。
    fun snapshot(): CaravanWeightStats = CaravanWeightStats(
        rounds = rounds,
        rankedCount = ranked,
        topKCount = topK,
        balancedCount = balanced,
        teaFirstCount = teaFirst,
        emptyCount = empty,
        invalidCount = invalid,
    )
}
