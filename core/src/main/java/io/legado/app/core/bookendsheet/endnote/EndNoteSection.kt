package io.legado.app.core.bookendsheet.endnote

/**
 * 章末注释区的聚合条目：某一章抽取出来的注释行集合，anchorOffset 用于回链章节锚点。
 * 纯数据载体，不持有时间或 IO 依赖，便于在 JVM 单测中直接构造断言。
 */
data class EndNoteSection(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val title: String,
    val lines: List<String>,
    val anchorOffset: Int
)
