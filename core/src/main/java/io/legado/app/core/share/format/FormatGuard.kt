package io.legado.app.core.share.format

import io.legado.app.core.share.content.ShareContent

/**
 * 内容格式闸：字数上下限校验、空内容拒绝、超长截断留痕。
 *
 * 为什么归 core：阈值判定与截断规则是纯函数，不碰存储 / 网络 / UI；本件不读时钟、
 * 不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸机械判红）。
 * 闸口之前的装配归 `core/share/content/`，闸后的渲染 / 导出归接线层。
 *
 * 〔口径冻结〕
 * - 字数按 [ShareContent.charCount]（正文段落字数，不含标题 / 出处 / 落款）计。
 * - 字数 < 下限落 [GuardOutcome.EmptyRejected]，不产可导出内容；下限 ≤ 0 时闸不拦空。
 * - 字数 > 上限落 [GuardOutcome.OverLimit]：正文按上限截断，切口补「…」，原值字数
 *   记在 [GuardOutcome.originalChars] 与原因串里留痕，不静默裁字、不报超限即丢弃。
 * - 上下限非法（上限 < 下限）按入参原值返回拒绝，不在内核里调换阈值。
 * - 纯函数：不改动入参结构体；截断产物为新 [ShareContent]。
 */
object FormatGuard {

    /** 默认字数下限（字）：正文一字未含即拒绝。 */
    const val MIN_CHARS: Int = 1

    /** 默认字数上限（字）：超过即截断留痕，避免单次分享文本过长。 */
    const val MAX_CHARS: Int = 2000

    /**
     * 闸口封闭结果：通过 / 空内容拒绝 / 超长截断 三态互斥，禁 `null`。
     */
    sealed interface GuardOutcome {

        /** 校验通过：[content] 原样可进排版 / 导出通道。 */
        data class Pass(val content: ShareContent) : GuardOutcome

        /** 空内容拒绝：[reason] 说明字数低于哪道闸，待补齐后可重试。 */
        data class EmptyRejected(val reason: String) : GuardOutcome

        /**
         * 超长截断：[content] 为按上限截断后的产物；[originalChars] 为截断前原文字数；
         * [reason] 记录原字数与上限，供回源核对。
         */
        data class OverLimit(
            val content: ShareContent,
            val reason: String,
            val originalChars: Int,
        ) : GuardOutcome
    }

    /**
     * 闸口入口：空内容先判，再判超长；阈值非法直接拒绝。
     *
     * @param content 待校验内容。
     * @param minChars 字数下限；默认 [MIN_CHARS]。
     * @param maxChars 字数上限；默认 [MAX_CHARS]。
     */
    fun check(
        content: ShareContent,
        minChars: Int = MIN_CHARS,
        maxChars: Int = MAX_CHARS,
    ): GuardOutcome {
        if (maxChars < minChars) {
            return GuardOutcome.EmptyRejected(
                "字数上限 $maxChars 低于下限 $minChars，阈值配置非法",
            )
        }
        val count = content.charCount
        if (count < minChars) {
            return GuardOutcome.EmptyRejected(
                "正文字数 $count 低于下限 $minChars，空内容拒绝导出",
            )
        }
        if (count > maxChars) {
            val truncated = truncate(content, maxChars)
            return GuardOutcome.OverLimit(
                content = truncated,
                reason = "原文 $count 字超过上限 $maxChars，已截断至 ${truncated.charCount} 字并留痕",
                originalChars = count,
            )
        }
        return GuardOutcome.Pass(content)
    }

    /** 按上限截正文：整段放得下就并入，放不满的尾段硬切并补「…」；标题 / 出处 / 落款保留。 */
    private fun truncate(content: ShareContent, maxChars: Int): ShareContent {
        val kept = mutableListOf<String>()
        var used = 0
        for (paragraph in content.paragraphs) {
            if (used >= maxChars) break
            when {
                used + paragraph.length <= maxChars -> {
                    kept += paragraph
                    used += paragraph.length
                }
                maxChars - used > 1 -> {
                    val room = maxChars - used
                    kept += paragraph.substring(0, room - 1) + "…"
                    used = maxChars
                }
                else -> break
            }
        }
        return content.copy(paragraphs = kept)
    }
}
