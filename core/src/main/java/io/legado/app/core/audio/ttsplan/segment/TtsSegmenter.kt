package io.legado.app.core.audio.ttsplan.segment

import io.legado.app.core.audio.ttsplan.segment.QuoteGuard.State

/**
 * TTS 朗读分段器（纯 JVM，零平台依赖）。
 *
 * 干什么：把章节正文切成可逐段播报的短句——按句末标点与长度上限切分；引号内不断句；
 * 超长无标点强切并留痕；纯空白段剔除。
 *
 * 〔划界〕本件只做文本切分，不接 TTS 引擎、不读时钟 / 网络 / 文件、不引 UI 类型；
 * 与既有件分工：`core/text/sentence/SentenceSplitter` 为通用窗口断句，
 * `core/voice/SpeechChunkPlanner` 为断句排队，本件面向朗读播报，额外带引号保护、
 * 强切留痕与空白剔除口径。
 *
 * 〔边界口径〕空串 / 全空白 → 空 segments；参数非法 → 回空报告并在 notes 写明原因，
 * 不抛异常、不返回 null。
 */
object TtsSegmenter {

    /**
     * 切分正文。纯函数：同输入两次结果逐字段一致，不读时钟 / 随机量。
     * 收口优先级固定：句末标点（引号外）→ 强切长度 → 常规上限处空白；顺序写死保证确定性。
     */
    fun split(text: String, policy: SegmentPolicy = SegmentPolicy()): SegmentReport {
        val invalid = policy.reasonIfInvalid()
        if (invalid != null) {
            return SegmentReport(emptyList(), 0, emptyList(), listOf("参数非法：$invalid"))
        }
        if (text.isEmpty()) {
            return SegmentReport(emptyList(), 0, emptyList(), listOf("原文为空：无段可切"))
        }

        val segments = mutableListOf<TtsSegment>()
        val forcedIndexes = mutableListOf<Int>()
        val notes = mutableListOf<String>()
        var droppedBlanks = 0
        var buf = StringBuilder()
        var qState = State()

        /** 收口当前缓冲；trim 后为空则记为被剔除空白段，不进成段列表。 */
        fun close(forced: Boolean) {
            val raw = buf.toString()
            val trimmed = raw.trim()
            buf = StringBuilder()
            if (trimmed.isEmpty()) {
                // 为什么：纯空白段不播报；缓冲非空但 trim 后为空才计数，避免空串误记。
                if (raw.isNotEmpty()) droppedBlanks++
                return
            }
            val idx = segments.size
            segments.add(TtsSegment(index = idx, text = trimmed, forcedBreak = forced, charCount = trimmed.length))
            if (forced) forcedIndexes.add(idx)
        }

        for (ch in text) {
            qState = QuoteGuard.apply(qState, ch)
            buf.append(ch)
            val atEnder = !qState.inside && ch in policy.sentenceEnders
            val atHardLimit = buf.length >= policy.hardBreakChars
            val atSoftLimitOutsideQuote = !qState.inside &&
                buf.length >= policy.maxCharsPerSegment && ch.isWhitespace()

            when {
                atEnder -> {
                    // 为什么：句末标点在引号外才收口；标点随段保留，播报停顿落在段尾。
                    close(forced = false)
                }
                atHardLimit -> {
                    // 为什么：到强切长度仍无标点收口，硬切并留痕，防止单段无限膨胀。
                    close(forced = true)
                }
                atSoftLimitOutsideQuote -> {
                    // 为什么：达常规上限后在空白处收口，避免把词从中间劈开。
                    close(forced = false)
                }
            }
        }
        if (buf.isNotEmpty()) close(forced = false)

        if (segments.isEmpty() && droppedBlanks == 0) {
            notes.add("全文无有效文本")
        }
        return SegmentReport(
            segments = segments.toList(),
            droppedBlankCount = droppedBlanks,
            forcedBreakIndexes = forcedIndexes.toList(),
            notes = notes.toList(),
        )
    }
}
