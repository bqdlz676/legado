package io.legado.app.core.stats.exporttext.lines

/**
 * 空表兜底：无数据时写一行说明，而不是空文件；恒非空。
 *
 * 为什么必须有说明行——空导出在文件层面与「导出失败」难以区分，
 * 一行「暂无数据」让接线层与用户都能认出这是空表而非故障。
 */
object LineEmpty {

    /** 默认说明文案。 */
    const val DEFAULT_HINT = "暂无统计数据"

    /** 兜底行：单条键值行，标签固定「说明」；空白提示回落默认文案。 */
    fun row(hint: String = DEFAULT_HINT): LineRow =
        LineRow("说明", hint.ifBlank { DEFAULT_HINT }, 0)

    /** 空批时返回兜底行排成的文本；非空批原样排版。 */
    fun render(rows: List<LineRow>, hint: String = DEFAULT_HINT): String =
        if (rows.isEmpty()) LineBuild.build(listOf(row(hint))) else LineBuild.build(rows)

    /** 恒非空判定：导出文本至少一行。 */
    fun isNonEmpty(text: String): Boolean = text.isNotEmpty()
}
