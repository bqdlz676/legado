package io.legado.app.core.quoteshare.share

import io.legado.app.core.quoteshare.quote.QuoteCard
import io.legado.app.core.quoteshare.quote.QuoteAttribution

/**
 * 分享文案拼装：把引文卡片拼成可分享文本。
 * 超长按句子边界截断；maxChars<=0 视为不截断。时间由 nowMs 入参传入，不读系统时钟。
 */
object ShareTextBuilder {

    /**
     * @param maxChars 正文最大字符数；<=0 表示不限制长度（兜底口径）。
     * @param includeFooter 是否附加落款（书名/署名/时间戳）。
     * @param nowMs 调用方传入的当前毫秒时间戳，仅作可回溯占位，不做日期格式化（禁 java.time）。
     */
    fun build(
        card: QuoteCard,
        maxChars: Int,
        includeFooter: Boolean,
        nowMs: Long
    ): SharePayload {
        val attribution = QuoteAttribution.build(card)
        // 落款只在显式开启时拼接；关闭时留空串，避免分享文本尾部残留署名。
        val footer = if (includeFooter) {
            "${card.bookTitle}｜$attribution｜$nowMs"
        } else {
            ""
        }
        val rawBody = card.text
        val truncated: Boolean
        val body: String
        if (maxChars <= 0 || rawBody.length <= maxChars) {
            // 兜底：maxChars<=0 或本就未超长，不截断、不置标记。
            truncated = false
            body = rawBody
        } else {
            val cut = truncateAtSentenceBoundary(rawBody, maxChars)
            body = cut.text
            truncated = cut.truncated
        }
        // 标题逐级回退：书名 → 章名 → 占位词，保证分享卡片永不缺标题。
        val title = card.bookTitle.ifBlank { card.chapterTitle.ifBlank { "引文" } }
        return SharePayload(
            title = title,
            body = body,
            quote = rawBody,
            footer = footer,
            truncated = truncated
        )
    }

    /**
     * 在 maxChars 内回退到最近句末；找不到句末则硬截断到 maxChars。
     * 句末标点覆盖中英文句号、问号、叹号、分号。
     */
    private fun truncateAtSentenceBoundary(text: String, maxChars: Int): Truncated {
        val head = text.substring(0, maxChars)
        val sentenceEnd = head.lastIndexOfAny(charArrayOf('。', '！', '？', '；', '.', '!', '?', ';'))
        return if (sentenceEnd >= 0) {
            val kept = head.substring(0, sentenceEnd + 1)
            // 句末之后仍有剩余文本才算真正截断；此分支进入时原文必超长，标记为 true。
            Truncated(kept, kept.length < text.length)
        } else {
            // 头部内无任何句末标点，只能按字符硬截断。
            Truncated(head, true)
        }
    }

    /** 截断结果内部载体：保留正文与截断标记，避免对外暴露双返回值细节。 */
    private data class Truncated(val text: String, val truncated: Boolean)
}
