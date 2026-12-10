package io.legado.app.core.dict.entry.sense

/**
 * 义项排序统计画像：跨轮累计的只读快照；与单次排序回执解耦，不污染 [SenseOrderOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入义项总数；`orderedCount` 为排序后存活条数；
 * `blankCount` 为空白剔除条数；`duplicateCount` 为去重条数；
 * 分量对得上：`inputCount = orderedCount + blankCount + duplicateCount`。
 */
data class SenseStats(
    val rounds: Int,
    val inputCount: Int,
    val orderedCount: Int,
    val blankCount: Int,
    val duplicateCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: SenseStats = SenseStats(0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            orderedCount: Int,
            blankCount: Int,
            duplicateCount: Int,
        ): SenseStats = SenseStats(rounds, inputCount, orderedCount, blankCount, duplicateCount)
    }
}

/**
 * 排序画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class SenseStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var orderedCount: Int = 0
    private var blankCount: Int = 0
    private var duplicateCount: Int = 0

    /** 记录一轮排序结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: SenseOrderOutcome) {
        rounds += 1
        when (outcome) {
            is SenseOrderOutcome.Ordered -> {
                orderedCount += outcome.senses.size
                blankCount += outcome.trace.droppedBlanks.size
                duplicateCount += outcome.trace.deduplicated.size
                inputCount += outcome.senses.size +
                    outcome.trace.droppedBlanks.size +
                    outcome.trace.deduplicated.size
            }
            is SenseOrderOutcome.Empty -> {
                // 空态轮次只留轮次，不凭空补一条空白分量；空白计数只认实际剔除条目。
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): SenseStats = SenseStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        orderedCount = orderedCount,
        blankCount = blankCount,
        duplicateCount = duplicateCount,
    )
}
