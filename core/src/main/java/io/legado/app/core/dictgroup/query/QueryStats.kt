package io.legado.app.core.dictgroup.query

/**
 * 检索统计画像：跨轮累计的只读快照；与单次检索回执解耦，不污染 [QueryOutcome]。
 *
 * 〔口径〕`rounds` 为喂入轮次；`inputCount` 为喂入候选记录总数；`matchCount` 为合并后命中条目数；
 * `exactCount` / `prefixCount` 两类命中分别累计；`blankCount` 为被剔除空白条数。
 */
data class QueryStats(
    val rounds: Int,
    val inputCount: Int,
    val matchCount: Int,
    val exactCount: Int,
    val prefixCount: Int,
    val blankCount: Int,
) {
    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: QueryStats = QueryStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            matchCount: Int,
            exactCount: Int,
            prefixCount: Int,
            blankCount: Int,
        ): QueryStats = QueryStats(
            rounds, inputCount, matchCount, exactCount, prefixCount, blankCount,
        )
    }
}

/**
 * 检索画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class QueryStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var matchCount: Int = 0
    private var exactCount: Int = 0
    private var prefixCount: Int = 0
    private var blankCount: Int = 0

    /** 记录一轮检索结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: QueryOutcome) {
        rounds += 1
        when (outcome) {
            is QueryOutcome.Matched -> {
                matchCount += outcome.matches.size
                exactCount += outcome.trace.exactCount
                prefixCount += outcome.trace.prefixCount
                blankCount += outcome.trace.droppedBlanks.size
                // 输入对账 = 命中来源条数 + 被剔空白；与喂入候选总数口径一致，便于核对漏数。
                inputCount += outcome.matches.sumOf { it.sources.size } +
                    outcome.trace.droppedBlanks.size
            }
            is QueryOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): QueryStats = QueryStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        matchCount = matchCount,
        exactCount = exactCount,
        prefixCount = prefixCount,
        blankCount = blankCount,
    )
}
