package io.legado.app.core.summary.score

/**
 * 摘要链路的最小句子单元。
 * index 为切句后的连续序号；start/end 为原文字符区间（end 闭开），用于跨步骤还原原文顺序。
 */
data class Sentence(
    val index: Int,
    val text: String,
    val start: Int,
    val end: Int
)
