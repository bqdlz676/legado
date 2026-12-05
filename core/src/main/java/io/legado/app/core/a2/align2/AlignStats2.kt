package io.legado.app.core.a2.align2

/**
 * 对齐表格画像只读快照。
 *
 * 为什么按动作分项计数：上层要对账「裁了几列、并了几行、推定 / 非法各几处」，
 * 混在一个单元格总数里无法定位是哪一步兜底。
 *
 * @param rounds 入表轮次
 * @param rowCount 回执行数
 * @param columnCount 回执列数
 * @param cellCount 回执单元格总数
 * @param trimmedColumns 裁剪的全空列数
 * @param mergedSpans 向上合并的跨行单元格个数
 * @param assumedCount 推定态单元格个数
 * @param clampedCount 钳制态单元格个数
 * @param invalidCount 非法态条目数
 */
data class AlignStats2(
    val rounds: Int,
    val rowCount: Int,
    val columnCount: Int,
    val cellCount: Int,
    val trimmedColumns: Int,
    val mergedSpans: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: AlignStats2 = AlignStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            rowCount: Int,
            columnCount: Int,
            cellCount: Int,
            trimmedColumns: Int,
            mergedSpans: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): AlignStats2 = AlignStats2(
            rounds = rounds,
            rowCount = rowCount,
            columnCount = columnCount,
            cellCount = cellCount,
            trimmedColumns = trimmedColumns,
            mergedSpans = mergedSpans,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：表格回执与分隔符回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class AlignStats2Recorder {

    private var rounds = 0
    private var rowCount = 0
    private var columnCount = 0
    private var cellCount = 0
    private var trimmedColumns = 0
    private var mergedSpans = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次表格化回执。 */
    fun recordTable(table: AlignTable2) {
        rounds++
        rowCount += table.rows.size
        columnCount += table.columnWidths.size
        cellCount += table.rows.sumOf { it.size }
        trimmedColumns += table.trimmedEmptyColumns
        mergedSpans += table.mergedVertical
        assumedCount += table.rows.flatten().count { it.mark == Mark2.ASSUMED }
        clampedCount += table.rows.flatten().count { it.mark == Mark2.CLAMPED }
        if (table.mark == Mark2.INVALID) invalidCount++
    }

    /** 上报一次分隔符识别回执。 */
    fun recordGuess(guess: DelimGuess2) {
        rounds++
        when (guess.mark) {
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
            Mark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): AlignStats2 = AlignStats2.snapshot(
        rounds = rounds,
        rowCount = rowCount,
        columnCount = columnCount,
        cellCount = cellCount,
        trimmedColumns = trimmedColumns,
        mergedSpans = mergedSpans,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
