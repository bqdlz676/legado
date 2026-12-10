package io.legado.app.core.quoteshare.quote

/**
 * 一张引文卡片：承载原文片段及其在章节正文中的定位偏移。
 * 纯 JVM 数据结构，不依赖 Android 类型；偏移用于选区吸附与重叠判定。
 */
data class QuoteCard(
    val id: String,
    val bookTitle: String,
    val author: String,
    val text: String,
    val chapterTitle: String,
    val startOffset: Int,
    val endOffset: Int
)
