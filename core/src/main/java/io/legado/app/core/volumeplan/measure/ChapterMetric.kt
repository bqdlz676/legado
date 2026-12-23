// 章节度量快照：index 为原始章节序号，title 为章节名，chars 为去空白后字数；纯数据，不持有正文。
package io.legado.app.core.volumeplan.measure

data class ChapterMetric(
    val index: Int,
    val title: String,
    val chars: Int
)
