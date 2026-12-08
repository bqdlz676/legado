package io.legado.app.core.textmetrics.count

/**
 * 文本度量计数结果：可见字符数、词数、段落数。
 * 三个量均为非负整数；纯数据载体，不持有可变性。
 */
data class CountReport(
    val chars: Int,
    val words: Int,
    val paragraphs: Int
)
