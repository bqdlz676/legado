package io.legado.app.core.dict.entry.lookup

/**
 * 检索统计画像：跨轮累计的只读快照；与单次检索回执解耦，不污染 [LookupOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入语料记录总数；`hitCount` 为合并后命中词面数；
 * `exactCount` / `prefixCount` / `nearCount` 三类命中分别累计；`blankCount` 为被剔除空白条数。
 */
data class LookupStats(
    val rounds: Int,
    val inputCount: Int,
    val hitCount: Int,
    val exactCount: Int,
    val prefixCount: Int,
    val nearCount: Int,
    val blankCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: LookupStats = LookupStats(0, 0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            hitCount: Int,
            exactCount: Int,
            prefixCount: Int,
            nearCount: Int,
            blankCount: Int,
        ): LookupStats = LookupStats(
            rounds, inputCount, hitCount, exactCount, prefixCount, nearCount, blankCount,
        )
    }
}

/**
 * 检索画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class LookupStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var hitCount: Int = 0
    private var exactCount: Int = 0
    private var prefixCount: Int = 0
    private var nearCount: Int = 0
    private var blankCount: Int = 0

    /** 记录一轮检索结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: LookupOutcome) {
        rounds += 1
        when (outcome) {
            is LookupOutcome.Hit -> {
                hitCount += outcome.entries.size
                exactCount += outcome.trace.exactCount
                prefixCount += outcome.trace.prefixCount
                blankCount += outcome.trace.droppedBlanks.size
                inputCount += outcome.entries.sumOf { it.sources.size } +
                    outcome.trace.droppedBlanks.size
            }
            is LookupOutcome.Suggested -> {
                nearCount += outcome.suggestions.size
                blankCount += outcome.trace.droppedBlanks.size
                inputCount += outcome.suggestions.sumOf { it.dictIds.size } +
                    outcome.trace.droppedBlanks.size
            }
            is LookupOutcome.Empty -> {
                // 空态轮次本身也计入一笔空白分量，不丢轮次。
                blankCount += outcome.droppedBlanks.size + 1
                inputCount += outcome.droppedBlanks.size + 1
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): LookupStats = LookupStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        hitCount = hitCount,
        exactCount = exactCount,
        prefixCount = prefixCount,
        nearCount = nearCount,
        blankCount = blankCount,
    )
}
