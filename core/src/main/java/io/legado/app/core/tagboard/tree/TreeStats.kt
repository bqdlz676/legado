package io.legado.app.core.tagboard.tree

/**
 * 归并统计画像：跨轮累计的只读快照；与单次归并回执解耦，不污染 [TreeOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入条目总数；`builtCount` / `cyclicCount` / `emptyCount`
 * 三类结论分别累计；`blankCount` 为被剔除空白条数；`deepCount` 为被截断的过深路径条数。
 */
data class TreeStats(
    val rounds: Int,
    val inputCount: Int,
    val builtCount: Int,
    val cyclicCount: Int,
    val emptyCount: Int,
    val blankCount: Int,
    val deepCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: TreeStats = TreeStats(0, 0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            builtCount: Int,
            cyclicCount: Int,
            emptyCount: Int,
            blankCount: Int,
            deepCount: Int,
        ): TreeStats = TreeStats(
            rounds, inputCount, builtCount, cyclicCount, emptyCount, blankCount, deepCount,
        )
    }
}

/**
 * 归并画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class TreeStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var builtCount: Int = 0
    private var cyclicCount: Int = 0
    private var emptyCount: Int = 0
    private var blankCount: Int = 0
    private var deepCount: Int = 0

    /** 记录一轮归并结论；空态 / 成环态也计入轮次与对应分量，不丢轮次。 */
    fun record(outcome: TreeOutcome) {
        rounds += 1
        when (outcome) {
            is TreeOutcome.Built -> {
                builtCount += 1
                blankCount += outcome.trace.droppedBlanks.size
                deepCount += outcome.trace.deepPaths.size
                inputCount += outcome.trace.droppedBlanks.size + outcome.trace.aliveCount
            }
            is TreeOutcome.Cyclic -> {
                cyclicCount += 1
            }
            is TreeOutcome.Empty -> {
                emptyCount += 1
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): TreeStats = TreeStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        builtCount = builtCount,
        cyclicCount = cyclicCount,
        emptyCount = emptyCount,
        blankCount = blankCount,
        deepCount = deepCount,
    )
}
