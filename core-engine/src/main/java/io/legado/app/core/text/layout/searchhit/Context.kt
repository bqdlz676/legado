package io.legado.app.core.text.layout.searchhit

/**
 * 命中上下文窗口：在命中前后各切若干字，供结果列表展示「前情 · 命中 · 后文」。
 *
 * 〔切字口径〕按字符（不是字节）截取，左右窗口各自独立计数；窗口只在命中所在章内
 * 切片，不跨章拼接邻章正文——跨章衔接由上层拿到邻章文本后另做，本层不越章取字。
 *
 * 〔留痕口径〕窗口字数 ≤0 回落默认值并标 [ContextWindow.clamped]；贴章首 / 章尾被
 * 截分别标 [ContextWindow.headTrim] / [ContextWindow.tailTrim]；命中终点超出本章
 * 正文长度（跨章 bleed）以起点所在章为准切片并标 [ContextWindow.crossChapter]。
 */
object Context {

    /** 窗口字数兜底默认值：调用方传 0 或负时左右各回落到这么多字。 */
    const val DEFAULT_CONTEXT_CHARS: Int = 40

    /**
     * 一处命中切出的上下文片段：前段 / 命中段 / 后段三段 + 四个边界留痕。
     *
     * @property beforeText 命中之前的上下文（章首被截时可能短于 [beforeChars]）。
     * @property matchedText 命中原文，原样取自 [Hit.matchedText]。
     * @property afterText 命中之后的上下文（章尾被截时可能短于 [afterChars]）。
     * @property headTrim 前段在章首被截：章内可用前文字少于请求的窗口字数。
     * @property tailTrim 后段在章尾被截：章内可用后文字少于请求的窗口字数。
     * @property clamped 左右任一窗口字数 ≤0，已回落 [DEFAULT_CONTEXT_CHARS]。
     * @property crossChapter 命中终点超出本章正文长度，属跨章命中，本段只取起点所在章。
     */
    data class ContextWindow(
        val beforeText: String,
        val matchedText: String,
        val afterText: String,
        val headTrim: Boolean,
        val tailTrim: Boolean,
        val clamped: Boolean,
        val crossChapter: Boolean,
    )

    /**
     * 切命中上下文窗口。
     *
     * 非法 [Hit]（见 [Hit.invalid]）不参与切片，返回空三段、不留边界痕；不抛异常。
     */
    fun window(
        text: String,
        hit: Hit,
        beforeChars: Int,
        afterChars: Int,
    ): ContextWindow {
        if (hit.invalid) {
            return ContextWindow("", hit.matchedText, "", false, false, false, false)
        }

        val clamped = beforeChars <= 0 || afterChars <= 0
        val before = if (beforeChars <= 0) DEFAULT_CONTEXT_CHARS else beforeChars
        val after = if (afterChars <= 0) DEFAULT_CONTEXT_CHARS else afterChars

        val crossChapter = hit.charEnd > text.length
        val headTrim = hit.charStart - before < 0
        val tailTrim = hit.charEnd + after > text.length

        val lo = maxOf(0, hit.charStart - before)
        val hi = minOf(text.length, hit.charEnd + after)
        val beforeEnd = minOf(hit.charStart, text.length)
        val afterStart = maxOf(hit.charEnd, 0)

        val matched = hit.matchedText.ifBlank {
            text.substring(maxOf(0, hit.charStart), minOf(text.length, hit.charEnd))
        }

        // 跨章 bleed 时命中终点已超出本章长度，后段起点越界，留空不再硬切。
        val beforeText = if (beforeEnd <= lo) "" else text.substring(lo, beforeEnd)
        val afterText = if (afterStart >= text.length) "" else text.substring(afterStart, hi)

        return ContextWindow(
            beforeText = beforeText,
            matchedText = matched,
            afterText = afterText,
            headTrim = headTrim,
            tailTrim = tailTrim,
            clamped = clamped,
            crossChapter = crossChapter,
        )
    }
}
