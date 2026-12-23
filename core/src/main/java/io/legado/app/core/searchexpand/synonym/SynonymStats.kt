package io.legado.app.core.searchexpand.synonym

/**
 * 扩展统计画像：跨轮累计的只读快照；与单次扩展回执解耦，不污染 [SynonymOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入词面总数；`expandedCount` 为输出主词面数；
 * `aliasCount` 为输出别名总条数；`blankCount` 为被剔除空白条数；
 * `truncatedCount` 为被上限截断丢弃的别名条数。
 */
data class SynonymStats(
    val rounds: Int,
    val inputCount: Int,
    val expandedCount: Int,
    val aliasCount: Int,
    val blankCount: Int,
    val truncatedCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: SynonymStats = SynonymStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            expandedCount: Int,
            aliasCount: Int,
            blankCount: Int,
            truncatedCount: Int,
        ): SynonymStats = SynonymStats(
            rounds, inputCount, expandedCount, aliasCount, blankCount, truncatedCount,
        )
    }
}

/**
 * 扩展画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class SynonymStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var expandedCount: Int = 0
    private var aliasCount: Int = 0
    private var blankCount: Int = 0
    private var truncatedCount: Int = 0

    /** 记录一轮扩展结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: SynonymOutcome) {
        rounds += 1
        when (outcome) {
            is SynonymOutcome.Expanded -> {
                expandedCount += outcome.variants.size
                aliasCount += outcome.variants.sumOf { it.aliases.size }
                blankCount += outcome.trace.droppedBlanks.size
                truncatedCount += outcome.trace.truncatedCount
                inputCount += outcome.variants.size + outcome.trace.droppedBlanks.size
            }
            is SynonymOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): SynonymStats = SynonymStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        expandedCount = expandedCount,
        aliasCount = aliasCount,
        blankCount = blankCount,
        truncatedCount = truncatedCount,
    )
}
