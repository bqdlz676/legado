package io.legado.app.core.summary.render

import io.legado.app.core.summary.pick.BudgetGuard
import io.legado.app.core.summary.pick.OrderRestore
import io.legado.app.core.summary.pick.SummaryPicker
import io.legado.app.core.summary.score.KeywordScorer
import io.legado.app.core.summary.score.ScoreNormalizer
import io.legado.app.core.summary.score.SentenceSplitter

/**
 * 摘要主链路：切句 → 打分 → 归一化 → 选句 → 预算裁剪 → 顺序还原。
 */
object SummaryBuilder {

    /**
     * 串联各子组件产出摘要。空文本（含纯空白）直接回空结果，不抛异常；
     * nowMs 为入参时间戳，预留摘要条目打标使用，本链路不读取系统时钟，保证纯函数可测。
     */
    fun build(
        text: String,
        keywords: Set<String>,
        maxSentences: Int,
        maxChars: Int,
        nowMs: Long
    ): SummaryResult {
        // nowMs 预留：后续若给句子加时间戳，直接取此入参，禁止在实现内另取系统时钟
        if (text.isBlank()) return SummaryResult(emptyList(), 0, false)

        val sentences = SentenceSplitter.split(text)
        if (sentences.isEmpty()) return SummaryResult(emptyList(), 0, false)

        val rawScores = KeywordScorer.score(sentences, keywords)
        val normalized = ScoreNormalizer.normalize(rawScores)

        val picked = SummaryPicker.pick(sentences, normalized, maxSentences)
        val trimmed = BudgetGuard.trimToChars(picked, maxChars)
        val ordered = OrderRestore.restore(trimmed)

        val usedChars = ordered.sumOf { it.text.length }
        // 预算环节丢弃了句子即视为截断；选句限额本身是正常摘要策略，不计入截断
        val truncated = ordered.size < picked.size
        return SummaryResult(ordered, usedChars, truncated)
    }
}
