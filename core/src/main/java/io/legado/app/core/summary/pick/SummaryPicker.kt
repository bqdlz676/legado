package io.legado.app.core.summary.pick

import io.legado.app.core.summary.score.Sentence

/**
 * 选句器：按归一化分数降序取前 N，再还原为原文顺序；同分按序号升序兜底。
 */
object SummaryPicker {

    // maxSentences 非法（<=0）时的兜底句数：调用方漏传预算也能给出可读的短摘要
    private const val DEFAULT_LIMIT = 3

    /**
     * 句子与分数按位置对齐；分数缺失的位置补 0，防止长度不一致时索引越界。
     * 排序阶段同分按 index 升序，选出后再按 index 还原原文顺序输出。
     */
    fun pick(sentences: List<Sentence>, scores: List<Float>, maxSentences: Int): List<Sentence> {
        if (sentences.isEmpty()) return emptyList()

        val limit = if (maxSentences <= 0) DEFAULT_LIMIT else maxSentences

        val indexed = sentences.mapIndexed { i, sentence ->
            sentence to scores.getOrElse(i) { 0f }
        }

        val top = indexed
            .sortedWith(
                compareByDescending<Pair<Sentence, Float>> { it.second }
                    .thenComparing { it.first.index }
            )
            .take(limit)

        // 还原原文顺序：摘要阅读必须符合正文先后，不能保留打分阶段的乱序
        return top.map { it.first }.sortedBy { it.index }
    }
}
