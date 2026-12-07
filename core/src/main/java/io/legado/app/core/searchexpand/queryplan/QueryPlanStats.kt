package io.legado.app.core.searchexpand.queryplan

/**
 * 规划统计画像：跨轮累计的只读快照；与单次规划回执解耦，不污染 [PlanOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入请求总数；`tokenCount` 为切分词元总数；
 * `stopwordCount` 为被判停用词的词元数；`passAllRounds` 为回落全通过轮次；
 * `blankCount` 为落空态剔除的空白 / 无片段请求数。
 */
data class QueryPlanStats(
    val rounds: Int,
    val inputCount: Int,
    val tokenCount: Int,
    val stopwordCount: Int,
    val passAllRounds: Int,
    val blankCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: QueryPlanStats = QueryPlanStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            tokenCount: Int,
            stopwordCount: Int,
            passAllRounds: Int,
            blankCount: Int,
        ): QueryPlanStats = QueryPlanStats(
            rounds, inputCount, tokenCount, stopwordCount, passAllRounds, blankCount,
        )
    }
}

/**
 * 规划画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class QueryPlanStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var tokenCount: Int = 0
    private var stopwordCount: Int = 0
    private var passAllRounds: Int = 0
    private var blankCount: Int = 0

    /** 记录一轮规划结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: PlanOutcome) {
        rounds += 1
        when (outcome) {
            is PlanOutcome.Planned -> {
                tokenCount += outcome.tokens.size
                stopwordCount += outcome.trace.stopwordCount
                inputCount += outcome.tokens.size
            }
            is PlanOutcome.PassAll -> {
                passAllRounds += 1
                tokenCount += outcome.tokens.size
                stopwordCount += outcome.trace.stopwordCount
                inputCount += outcome.tokens.size
            }
            is PlanOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): QueryPlanStats = QueryPlanStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        tokenCount = tokenCount,
        stopwordCount = stopwordCount,
        passAllRounds = passAllRounds,
        blankCount = blankCount,
    )
}
