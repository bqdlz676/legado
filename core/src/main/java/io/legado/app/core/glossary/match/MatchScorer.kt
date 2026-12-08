package io.legado.app.core.glossary.match

/**
 * 命中打分：纯函数，无随机、无外部状态，同一输入恒得同一分数。
 * 适用条件：基础分取命中长度；句首命中额外加权，便于优先展示句首生词。
 */
object MatchScorer {

    // 句首命中加权值：与长度分拉开档次，但不压过长词的长度优势。
    private const val SENTENCE_START_BONUS = 5

    fun score(range: MatchRange, text: String): Int {
        val length = (range.end - range.start).coerceAtLeast(0)
        // 基础分 = 命中长度：片段越长词义越完整，权重越高。
        var total = length
        if (isSentenceStart(range.start, text)) total += SENTENCE_START_BONUS
        return total
    }

    private fun isSentenceStart(start: Int, text: String): Boolean {
        if (start <= 0) return true
        val prev = text[start - 1]
        // 前一字符为句读标点或换行，视为新句起点；空格分隔不算句首。
        return prev in "。！？!?；;\n"
    }
}
