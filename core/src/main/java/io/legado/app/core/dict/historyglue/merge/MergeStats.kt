package io.legado.app.core.dict.historyglue.merge

/**
 * 归并统计画像：跨轮累计的只读快照；与单次归并回执解耦，不污染 [MergeOutcome]。
 *
 * 〔口径〕`totalHits` 即存活条目次数之和（合并后的查询总命中数），`duplicateCount` 为
 * 被并掉的重复条数；三者对得上：`inputCount = mergedCount + blankCount` 之外，
 * `totalHits = 存活 count 之和`。
 */
data class MergeStats(
    val rounds: Int,
    val inputCount: Int,
    val mergedCount: Int,
    val blankCount: Int,
    val duplicateCount: Int,
    val totalHits: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: MergeStats = MergeStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            mergedCount: Int,
            blankCount: Int,
            duplicateCount: Int,
            totalHits: Int,
        ): MergeStats = MergeStats(rounds, inputCount, mergedCount, blankCount, duplicateCount, totalHits)
    }
}

/**
 * 归并画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class MergeStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var mergedCount: Int = 0
    private var blankCount: Int = 0
    private var duplicateCount: Int = 0
    private var totalHits: Int = 0

    /** 记录一轮归并结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: MergeOutcome) {
        rounds += 1
        when (outcome) {
            is MergeOutcome.Merged -> {
                mergedCount += outcome.entries.size
                blankCount += outcome.trace.droppedBlanks.size
                duplicateCount += outcome.trace.duplicates.size
                totalHits += outcome.entries.sumOf { it.count }
                inputCount += outcome.entries.sumOf { it.count } +
                    outcome.trace.droppedBlanks.size +
                    outcome.trace.duplicates.size
            }
            is MergeOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): MergeStats = MergeStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        mergedCount = mergedCount,
        blankCount = blankCount,
        duplicateCount = duplicateCount,
        totalHits = totalHits,
    )
}
