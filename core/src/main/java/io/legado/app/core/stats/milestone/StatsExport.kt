package io.legado.app.core.stats.milestone

import io.legado.app.core.stats.model.DailyBucket

/**
 * 统计结果导出：CSV 与 Markdown 表格两种纯文本形态。
 *
 * 导出只做格式化，不碰 IO（写文件、挂网络归上层）；字段全是整数，天然不含逗号，无需
 * 转义引号。行序一律按 [DailyBucket.dayIndex] 升序；末尾不加多余空行。
 */
object StatsExport {

    /** CSV 表头；列序固定。 */
    private const val CSV_HEADER: String = "day,minutes,chars,books"

    /**
     * 导出 CSV 文本。表头恒在首行；空表仅出表头。行内字段以逗号分隔，整体以 `\n` 连接，
     * 末尾不补换行符。
     */
    fun toCsv(buckets: List<DailyBucket>): String {
        val rows = buckets.sortedBy { it.dayIndex }
            .map { "${it.dayIndex},${it.minutes},${it.chars},${it.books}" }
        return (listOf(CSV_HEADER) + rows).joinToString("\n")
    }

    /**
     * 导出 Markdown 表格。表头与分隔行恒在；各列按内容最大宽度补齐空格，保证竖线对齐；
     * 空表仍出表头与分隔行。
     */
    fun toMarkdownTable(buckets: List<DailyBucket>): String {
        val sorted = buckets.sortedBy { it.dayIndex }
        val headers = listOf("day", "minutes", "chars", "books")
        val rows = sorted.map {
            listOf(
                it.dayIndex.toString(),
                it.minutes.toString(),
                it.chars.toString(),
                it.books.toString(),
            )
        }
        val widths = headers.indices.map { col ->
            maxOf(headers[col].length, rows.maxOfOrNull { it[col].length } ?: 0)
        }
        fun pad(text: String, col: Int): String = text.padEnd(widths[col])
        val headerLine = "| " + headers.mapIndexed { c, h -> pad(h, c) }.joinToString(" | ") + " |"
        val dividerLine = "| " + widths.map { "-".repeat(it) }.joinToString(" | ") + " |"
        val bodyLines = rows.map { row ->
            "| " + row.mapIndexed { c, v -> pad(v, c) }.joinToString(" | ") + " |"
        }
        return (listOf(headerLine, dividerLine) + bodyLines).joinToString("\n")
    }
}
