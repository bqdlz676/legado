package io.legado.app.core.dictgroup.grouping

/**
 * 分组统计画像：跨轮累计的只读快照；与单次分组回执解耦，不污染 [GroupOutcome]。
 *
 * 〔口径〕`rounds` 为喂入轮次；`inputCount` 为喂入语料记录总数；`groupCount` 为成桶数；
 * `entryCount` 为存活条目数；`blankCount` 为被剔除空白条数；`unclassifiedCount` 为兜底桶条目数。
 */
data class GroupStats(
    val rounds: Int,
    val inputCount: Int,
    val groupCount: Int,
    val entryCount: Int,
    val blankCount: Int,
    val unclassifiedCount: Int,
) {
    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: GroupStats = GroupStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            groupCount: Int,
            entryCount: Int,
            blankCount: Int,
            unclassifiedCount: Int,
        ): GroupStats = GroupStats(
            rounds, inputCount, groupCount, entryCount, blankCount, unclassifiedCount,
        )
    }
}

/**
 * 分组画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class GroupStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var groupCount: Int = 0
    private var entryCount: Int = 0
    private var blankCount: Int = 0
    private var unclassifiedCount: Int = 0

    /** 记录一轮分组结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: GroupOutcome) {
        rounds += 1
        when (outcome) {
            is GroupOutcome.Grouped -> {
                val alive = outcome.buckets.sumOf { it.entries.size }
                groupCount += outcome.buckets.size
                entryCount += alive
                blankCount += outcome.trace.droppedBlanks.size
                unclassifiedCount += outcome.trace.unclassifiedCount
                // 输入对账 = 存活条目 + 被剔空白；与喂入总数口径一致，便于上层核对漏数。
                inputCount += alive + outcome.trace.droppedBlanks.size
            }
            is GroupOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): GroupStats = GroupStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        groupCount = groupCount,
        entryCount = entryCount,
        blankCount = blankCount,
        unclassifiedCount = unclassifiedCount,
    )
}
