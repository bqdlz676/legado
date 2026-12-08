package io.legado.app.core.glossary.card

/**
 * 生词卡：score 为匹配阶段打出的权重；context 为截取的上下文片段。
 * 适用条件：纯展示数据，不持有复习计划、时间戳或调度状态。
 */
data class TermCard(
    val termId: String,
    val word: String,
    val reading: String,
    val context: String,
    val score: Int
)
