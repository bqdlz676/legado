package io.legado.app.core.tagboard.column

/**
 * 分栏统计画像：跨轮累计的只读快照；与单次分栏回执解耦，不污染 [BoardOutcome]。
 *
 * 〔口径〕`inputCount` 为喂入条目总数；`boardCount` / `emptyCount` 两类结论分别累计；
 * `columnCount` 为出栏总数；`entryCount` 为栏内条目总数；`blankCount` 为被剔除空白条数；
 * `placeholderCount` 为占位空栏数；`cappedCount` 为超上限被裁栏数。
 */
data class ColumnStats(
    val rounds: Int,
    val inputCount: Int,
    val boardCount: Int,
    val emptyCount: Int,
    val columnCount: Int,
    val entryCount: Int,
    val blankCount: Int,
    val placeholderCount: Int,
    val cappedCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: ColumnStats = ColumnStats(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            inputCount: Int,
            boardCount: Int,
            emptyCount: Int,
            columnCount: Int,
            entryCount: Int,
            blankCount: Int,
            placeholderCount: Int,
            cappedCount: Int,
        ): ColumnStats = ColumnStats(
            rounds, inputCount, boardCount, emptyCount, columnCount,
            entryCount, blankCount, placeholderCount, cappedCount,
        )
    }
}

/**
 * 分栏画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class ColumnStatsRecorder {

    private var rounds: Int = 0
    private var inputCount: Int = 0
    private var boardCount: Int = 0
    private var emptyCount: Int = 0
    private var columnCount: Int = 0
    private var entryCount: Int = 0
    private var blankCount: Int = 0
    private var placeholderCount: Int = 0
    private var cappedCount: Int = 0

    /** 记录一轮分栏结论；空态也计入轮次与空白分量，不丢轮次。 */
    fun record(outcome: BoardOutcome) {
        rounds += 1
        when (outcome) {
            is BoardOutcome.Boarded -> {
                boardCount += 1
                columnCount += outcome.columns.size
                entryCount += outcome.columns.sumOf { it.entries.size }
                placeholderCount += outcome.trace.placeholderTags.size
                cappedCount += outcome.trace.cappedTags.size
                blankCount += outcome.trace.droppedBlanks.size
                inputCount += outcome.trace.droppedBlanks.size + entryCountInRound(outcome)
            }
            is BoardOutcome.Empty -> {
                emptyCount += 1
                blankCount += outcome.droppedBlanks.size
                inputCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): ColumnStats = ColumnStats.snapshot(
        rounds = rounds,
        inputCount = inputCount,
        boardCount = boardCount,
        emptyCount = emptyCount,
        columnCount = columnCount,
        entryCount = entryCount,
        blankCount = blankCount,
        placeholderCount = placeholderCount,
        cappedCount = cappedCount,
    )

    /** 本轮栏内条目数；仅用于画像分量，不改写出栏结构。 */
    private fun entryCountInRound(outcome: BoardOutcome.Boarded): Int =
        outcome.columns.sumOf { it.entries.size }
}
