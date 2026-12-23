package io.legado.app.core.dictgroup.order

/**
 * 排序统计画像：跨轮累计的只读快照；与单次排序回执解耦，不污染 [OrderOutcome]。
 *
 * 〔口径〕`rounds` 为喂入轮次；`inputCount` 为喂入条目总数；`entryCount` 为存活条目数；
 * `duplicateCount` 为被剔重复条数；`blankCount` 为被剔空白条数；`emptyBucketCount` 为被剔空桶数。
 */
data class OrderStats(
    val rounds: Int,
    val inputCount: Int,
    val entryCount: Int,
    val duplicateCount: Int,
    val blankCount: Int,
    val emptyBucketCount: Int,
) {
    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: OrderStats = OrderStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            entryCount: Int,
            duplicateCount: Int,
            blankCount: Int,
            emptyBucketCount: Int,
        ): OrderStats = OrderStats(
            rounds, inputCount, entryCount, duplicateCount, blankCount, emptyBucketCount,
        )
    }
}

/**
 * 排序画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class OrderStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var entryCount: Int = 0
    private var duplicateCount: Int = 0
    private var blankCount: Int = 0
    private var emptyBucketCount: Int = 0

    /** 记录一轮排序结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: OrderOutcome) {
        rounds += 1
        when (outcome) {
            is OrderOutcome.Ordered -> {
                val alive = outcome.buckets.sumOf { it.entries.size }
                entryCount += alive
                duplicateCount += outcome.trace.duplicates.size
                blankCount += outcome.trace.droppedBlanks.size
                emptyBucketCount += outcome.trace.droppedEmptyBuckets
                // 输入对账 = 存活条目 + 被剔空白；重复条目本属存活集合内的二次剔除，不重复加回。
                inputCount += alive + outcome.trace.droppedBlanks.size
            }
            is OrderOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): OrderStats = OrderStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        entryCount = entryCount,
        duplicateCount = duplicateCount,
        blankCount = blankCount,
        emptyBucketCount = emptyBucketCount,
    )
}
