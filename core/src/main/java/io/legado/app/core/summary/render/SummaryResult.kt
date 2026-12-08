package io.legado.app.core.summary.render

import io.legado.app.core.summary.score.Sentence

/**
 * 摘要产出的不可变结果：最终句子、实际占用字符数、是否被预算截断。
 */
data class SummaryResult(
    val sentences: List<Sentence>,
    val usedChars: Int,
    val truncated: Boolean
)
