package io.legado.app.core.searchexpand.ranker

/**
 * 排序统计画像：跨轮累计的只读快照；与单次排序回执解耦，不污染 [RankOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入候选总数；`rankedCount` 为输出条目数；
 * `boostedCount` 为拿到位次加分的候选数；`tieBrokenCount` 为词长拆开的同分对数；
 * `blankCount` 为被剔除空白候选条数。
 */
data class RankerStats(
    val rounds: Int,
    val inputCount: Int,
    val rankedCount: Int,
    val boostedCount: Int,
    val tieBrokenCount: Int,
    val blankCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: RankerStats = RankerStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            rankedCount: Int,
            boostedCount: Int,
            tieBrokenCount: Int,
            blankCount: Int,
        ): RankerStats = RankerStats(
            rounds, inputCount, rankedCount, boostedCount, tieBrokenCount, blankCount,
        )
    }
}

/**
 * 排序画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class RankerStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var rankedCount: Int = 0
    private var boostedCount: Int = 0
    private var tieBrokenCount: Int = 0
    private var blankCount: Int = 0

    /** 记录一轮排序结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: RankOutcome) {
        rounds += 1
        when (outcome) {
            is RankOutcome.Ranked -> {
                rankedCount += outcome.items.size
                boostedCount += outcome.trace.positionBoosted
                tieBrokenCount += outcome.trace.tieBrokenByLength
                blankCount += outcome.trace.blankCount
                inputCount += outcome.items.size + outcome.trace.blankCount
            }
            is RankOutcome.Empty -> {
                blankCount += outcome.blankCount
                inputCount += outcome.blankCount
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): RankerStats = RankerStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        rankedCount = rankedCount,
        boostedCount = boostedCount,
        tieBrokenCount = tieBrokenCount,
        blankCount = blankCount,
    )
}
