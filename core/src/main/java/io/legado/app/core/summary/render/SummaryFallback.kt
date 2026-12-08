package io.legado.app.core.summary.render

import io.legado.app.core.summary.score.Sentence

/**
 * 兜底摘要：主链路无可选内容时，直接取原文开头按预算截断，保证界面永远有可读文本。
 */
object SummaryFallback {

    /**
     * maxChars <= 0 视为不限预算：保留完整开头且 truncated=false；
     * 超长时按字符数硬截断，truncated 置 true；空文本回空结果。
     * 兜底路径不再切句，以整段开头构造一个占位句，维持上层数据结构一致。
     */
    fun fromHead(text: String, maxChars: Int): SummaryResult {
        if (text.isBlank()) return SummaryResult(emptyList(), 0, false)

        val body = if (maxChars <= 0 || text.length <= maxChars) {
            text
        } else {
            text.substring(0, maxChars)
        }
        val truncated = maxChars > 0 && text.length > maxChars

        val placeholder = Sentence(0, body, 0, body.length)
        return SummaryResult(listOf(placeholder), body.length, truncated)
    }
}
