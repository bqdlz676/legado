package io.legado.app.core.a2.csvx2

/**
 * CSV 批次只读统计快照。
 *
 * @param lineCount 已解析行（emptyLine 不计入）
 * @param unclosedCount 引号未闭合行数
 * @param emptyLineCount 跳过的空白行数
 * @param invalidCount 转义拒收（null 字段）次数
 * @param avgFieldCount 平均字段数（总字段数 / 已解析行）；无解析行为 0
 */
data class CsvStats(
    val lineCount: Long,
    val unclosedCount: Long,
    val emptyLineCount: Long,
    val invalidCount: Long,
    val avgFieldCount: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: CsvStats = CsvStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * CSV 统计累加器：切分行与转义结果就地上报，取 [snapshot] 冻结一帧。
 *
 * 为什么均值按已解析行摊：空行没有字段口径，混进分母会把平均字段数压低；
 * unclosed 行仍有已读字段，计入字段口径，只单独留痕。
 */
class CsvStatsRecorder {

    private var lineCount = 0L
    private var unclosedCount = 0L
    private var emptyLineCount = 0L
    private var invalidCount = 0L
    private var totalFields = 0L
    private var fieldLines = 0L

    /** 上报一行切分结果。 */
    fun record(line: CsvLine) {
        if (line.emptyLine) {
            emptyLineCount++
            return
        }
        lineCount++
        if (line.unclosed) unclosedCount++
        totalFields += line.fields.size
        fieldLines++
    }

    /** 上报一次字段转义；invalid 字段不计入任何字段口径。 */
    fun record(field: EscapedField) {
        if (field.invalid) invalidCount++
    }

    /** 取当前计数只读快照；均值无解析行返 0 不除零。 */
    fun snapshot(): CsvStats {
        val avg = if (fieldLines == 0L) 0.0 else totalFields.toDouble() / fieldLines
        return CsvStats(
            lineCount = lineCount,
            unclosedCount = unclosedCount,
            emptyLineCount = emptyLineCount,
            invalidCount = invalidCount,
            avgFieldCount = avg,
        )
    }
}
