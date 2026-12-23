package io.legado.app.core.tagboard.heat

/**
 * 定级统计画像：跨轮累计的只读快照；与单次定级回执解耦，不污染 [HeatOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入条目总数；`rankedCount` / `emptyCount` 两类结论分别累计；
 * `hotCount` / `warmCount` / `coldCount` 三档分别累计；`blankCount` 为被剔除空白条数。
 */
data class HeatStats(
    val rounds: Int,
    val inputCount: Int,
    val rankedCount: Int,
    val emptyCount: Int,
    val hotCount: Int,
    val warmCount: Int,
    val coldCount: Int,
    val blankCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: HeatStats = HeatStats(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            rankedCount: Int,
            emptyCount: Int,
            hotCount: Int,
            warmCount: Int,
            coldCount: Int,
            blankCount: Int,
        ): HeatStats = HeatStats(
            rounds, inputCount, rankedCount, emptyCount,
            hotCount, warmCount, coldCount, blankCount,
        )
    }
}

/**
 * 定级画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class HeatStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var rankedCount: Int = 0
    private var emptyCount: Int = 0
    private var hotCount: Int = 0
    private var warmCount: Int = 0
    private var coldCount: Int = 0
    private var blankCount: Int = 0

    /** 记录一轮定级结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: HeatOutcome) {
        rounds += 1
        when (outcome) {
            is HeatOutcome.Ranked -> {
                rankedCount += 1
                hotCount += outcome.tiers[HeatTier.HOT].orEmpty().size
                warmCount += outcome.tiers[HeatTier.WARM].orEmpty().size
                coldCount += outcome.tiers[HeatTier.COLD].orEmpty().size
                blankCount += outcome.trace.droppedBlanks.size
                inputCount += outcome.trace.droppedBlanks.size + outcome.ranks.size +
                    outcome.trace.mergedDuplicateCount
            }
            is HeatOutcome.Empty -> {
                emptyCount += 1
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): HeatStats = HeatStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        rankedCount = rankedCount,
        emptyCount = emptyCount,
        hotCount = hotCount,
        warmCount = warmCount,
        coldCount = coldCount,
        blankCount = blankCount,
    )
}
