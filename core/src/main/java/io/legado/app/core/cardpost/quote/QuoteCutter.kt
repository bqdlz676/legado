package io.legado.app.core.cardpost.quote

/**
 * 引文裁切门面 · 句界落刀 + 引号整对保护 + 首尾省略号（纯 JVM，零平台依赖）。
 *
 * 规则口径：
 * - 按句界裁而非硬切：优先整句保留，切点只落在句界标点之后；首句即超上限才硬切兜底，
 *   并在 [QuoteClip.cutAtSentenceBoundary] 标 `false` 供上层识别。
 * - 保留完整引号对内文本：切点若落在一对配对引号内部，整对回退（头锚点退回开引号前，
 *   尾锚点退过闭引号后），不留半开引号。
 * - 首尾省略号：被裁掉的一侧出省略号；保留侧不出。
 * - 上限可调：保留字数上限由 [QuoteCutterConfig.maxChars] 给定，不含省略号字数。
 */
object QuoteCutter {

    /**
     * 对一段引文按配置裁切。
     * @param text 原文引文；空串返回空片段，不崩。
     * @param config 裁切配置（上限 / 锚点 / 省略号文案）。
     * @return 两态互斥结果：片段 / 数据不足。
     */
    fun cut(text: String, config: QuoteCutterConfig): QuoteCutResult {
        // 配置闸：上限非正无从裁起；不猜默认上限兜底。
        if (config.maxChars <= 0) {
            return QuoteCutResult.InsufficientData(
                "裁切上限 ${config.maxChars}（≤ 0），配置非法；须上层回传正字数上限",
            )
        }
        // 空文本：空片段，两侧均不出省略号；空态是正常结果而非异常。
        if (text.isEmpty()) {
            return QuoteCutResult.Clipped(
                QuoteClip(
                    text = "",
                    headEllipsis = false,
                    tailEllipsis = false,
                    retainedChars = 0,
                    droppedChars = 0,
                    cutAtSentenceBoundary = false,
                ),
            )
        }
        // 未超上限：整段保留，不出省略号，不做句界切分。
        if (text.length <= config.maxChars) {
            return QuoteCutResult.Clipped(
                QuoteClip(
                    text = text,
                    headEllipsis = false,
                    tailEllipsis = false,
                    retainedChars = text.length,
                    droppedChars = 0,
                    cutAtSentenceBoundary = true,
                ),
            )
        }

        val sentences = splitSentences(text)
        return when (config.anchor) {
            QuoteAnchor.HEAD -> cutHead(text, sentences, config)
            QuoteAnchor.TAIL -> cutTail(text, sentences, config)
        }
    }

    // ---- 内部实现 ----

    /** 头锚点：从头累加整句；超出即停，尾部出省略号。 */
    private fun cutHead(
        text: String,
        sentences: List<String>,
        config: QuoteCutterConfig,
    ): QuoteCutResult {
        val kept = StringBuilder()
        for (sentence in sentences) {
            if (kept.length + sentence.length <= config.maxChars) {
                kept.append(sentence)
            } else {
                break
            }
        }
        var keptLen = kept.length
        var atBoundary = true
        if (keptLen == 0) {
            // 首句即超上限：整句保不住，硬切到上限；标记非句界，交上层决定是否再分段。
            keptLen = config.maxChars
            atBoundary = false
        }
        // 引号保护：切点跨未闭合引号对内，回退到开引号之前，整对引号不进片段。
        keptLen = trimCrossingOpen(text, keptLen)
        val retained = text.substring(0, keptLen)
        val tailDropped = keptLen < text.length
        return QuoteCutResult.Clipped(
            QuoteClip(
                text = retained + if (tailDropped) config.tailEllipsis else "",
                headEllipsis = false,
                tailEllipsis = tailDropped,
                retainedChars = keptLen,
                droppedChars = text.length - keptLen,
                cutAtSentenceBoundary = atBoundary,
            ),
        )
    }

    /** 尾锚点：从尾累加整句；超出即停，首部出省略号。 */
    private fun cutTail(
        text: String,
        sentences: List<String>,
        config: QuoteCutterConfig,
    ): QuoteCutResult {
        val kept = StringBuilder()
        for (sentence in sentences.asReversed()) {
            if (kept.length + sentence.length <= config.maxChars) {
                kept.insert(0, sentence)
            } else {
                break
            }
        }
        var start = text.length - kept.length
        var atBoundary = true
        if (kept.isEmpty()) {
            // 末句即超上限：硬切尾部一段；标记非句界。
            start = text.length - config.maxChars
            atBoundary = false
        }
        // 引号保护：保留段开头跨在某对引号内部，则退过该闭引号，整对引号不进片段。
        start = shiftPastCrossingClose(text, start)
        val retained = text.substring(start)
        val headDropped = start > 0
        return QuoteCutResult.Clipped(
            QuoteClip(
                text = (if (headDropped) config.headEllipsis else "") + retained,
                headEllipsis = headDropped,
                tailEllipsis = false,
                retainedChars = retained.length,
                droppedChars = text.length - retained.length,
                cutAtSentenceBoundary = atBoundary,
            ),
        )
    }

    /**
     * 句界切分：句界标点附着在前一句末尾；无标点的余文自成一句。
     * 为什么附着标点：切点落在标点之后才算整句保留，标点随句走才不会把句号留在被裁侧。
     */
    private fun splitSentences(text: String): List<String> {
        val sentences = ArrayList<String>()
        var start = 0
        for (index in text.indices) {
            if (QuoteRules.SENTENCE_DELIMITERS.contains(text[index])) {
                sentences.add(text.substring(start, index + 1))
                start = index + 1
            }
        }
        if (start < text.length) sentences.add(text.substring(start))
        return sentences
    }

    /** 头锚点回退：切点落在引号对内时，保留段退到开引号之前。 */
    private fun trimCrossingOpen(text: String, keptLen: Int): Int {
        var len = keptLen
        for (span in QuoteMatcher.matchedSpans(text)) {
            if (span.openIndex < len && span.closeIndex >= len) {
                len = span.openIndex
            }
        }
        return len.coerceAtLeast(0)
    }

    /** 尾锚点后退：保留段开头跨在引号对内时，起点退过闭引号之后。 */
    private fun shiftPastCrossingClose(text: String, start: Int): Int {
        var from = start
        for (span in QuoteMatcher.matchedSpans(text)) {
            if (span.openIndex < from && span.closeIndex >= from) {
                from = span.closeIndex + 1
            }
        }
        return from.coerceAtMost(text.length)
    }
}
