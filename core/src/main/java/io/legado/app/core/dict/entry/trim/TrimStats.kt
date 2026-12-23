package io.legado.app.core.dict.entry.trim

/**
 * 释义裁剪统计画像：跨轮累计的只读快照；与单次裁剪回执解耦，不污染 [TrimOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入释义总数；`trimmedCount` 为裁剪后存活条数；
 * `blankCount` 为空白剔除条数；`ellipsisCount` 为实际挂省略号的截断条数。
 */
data class TrimStats(
    val rounds: Int,
    val inputCount: Int,
    val trimmedCount: Int,
    val blankCount: Int,
    val ellipsisCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: TrimStats = TrimStats(0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            trimmedCount: Int,
            blankCount: Int,
            ellipsisCount: Int,
        ): TrimStats = TrimStats(rounds, inputCount, trimmedCount, blankCount, ellipsisCount)
    }
}

/**
 * 裁剪画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class TrimStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var trimmedCount: Int = 0
    private var blankCount: Int = 0
    private var ellipsisCount: Int = 0

    /** 记录一轮裁剪结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: TrimOutcome) {
        rounds += 1
        when (outcome) {
            is TrimOutcome.Trimmed -> {
                trimmedCount += outcome.senses.size
                blankCount += outcome.trace.droppedBlanks.size
                ellipsisCount += outcome.trace.truncated.size
                inputCount += outcome.senses.size + outcome.trace.droppedBlanks.size
            }
            is TrimOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): TrimStats = TrimStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        trimmedCount = trimmedCount,
        blankCount = blankCount,
        ellipsisCount = ellipsisCount,
    )
}
