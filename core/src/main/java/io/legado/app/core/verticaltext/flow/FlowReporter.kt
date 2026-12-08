package io.legado.app.core.verticaltext.flow

/**
 * 由已排列与剩余文本生成报告。
 * nowMs 由调用方传入（禁系统时钟），作为报告时间锚预留；本版报告字段不含时间，
 * 入参保留是为后续追溯与快照对比留口。
 */
object FlowReporter {

    @Suppress("UNUSED_PARAMETER") // nowMs 为预留时间锚，当前版本不写入字段
    fun build(columns: List<String>, remainder: String, nowMs: Long): FlowReport {
        val columnCount = columns.size
        // charsPerColumn 取各列字数最大值，反映单列占用峰值；空列表记 0。
        val charsPerColumn = if (columns.isEmpty()) 0 else columns.maxOf { it.length }
        return FlowReport(
            columns = columnCount,
            charsPerColumn = charsPerColumn,
            remainderChars = remainder.length
        )
    }
}
