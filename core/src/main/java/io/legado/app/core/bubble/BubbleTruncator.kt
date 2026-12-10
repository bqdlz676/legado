package io.legado.app.core.bubble

/**
 * 气泡正文截断 / 展开纯函数裁决器（core 侧纯 JVM：只做字符串切分与状态推进，不引 Android / ui 类型，
 * 不抛检查异常，所有边界进 [BubbleTruncationState] sealed 分支）。
 *
 * 〔口径〕字数按 [String.length] 计（一个全角汉字算一字，与既有 [BubbleContextEnricher] 摘录口径一致）；
 * 行数按 `\n` 分隔计。双阈值取更紧的一档触发；截断点优先落句读标点后，其次换行边界，都找不到才退硬位置
 * 并标 [BoundaryKind.HARD]。省略号字符由渲染层补，本件只给落点，不在保留段里塞省略号。
 *
 * 〔阈值〕默认值集中在 [BubbleTruncationBudget]；调用方可传预算覆盖，≤ 0 的非法预算按默认值收口，
 * 不把非法配置混进正常结论。
 */
object BubbleTruncator {

    /** 句读边界字符：保留段在这些字符后收口；逗号顿号属句内停顿，不作为切段边界（与 Enricher 口径一致）。 */
    private val SENTENCE_ENDERS: CharArray = charArrayOf('。', '！', '？', '；', '!', '?', ';')

    /**
     * 截断入口：对一段正文按字数 / 行数预算出初始状态。
     *
     * 校验顺序：空串闸 → 纯空白闸 → 超长拒绝闸 → 预算兜底 → 双阈值判定 → 边界查找。
     *
     * @param text 待截断正文。
     * @param charBudget 字数保留上限；≤ 0 按 [BubbleTruncationBudget.MAX_CHARS] 收口。
     * @param lineBudget 行数保留上限；≤ 0 按 [BubbleTruncationBudget.MAX_LINES] 收口。
     * @param rejectAbove 超长拒绝线；≤ 0 按 [BubbleTruncationBudget.REJECT_ABOVE_CHARS] 收口。
     * @return [BubbleTruncationState.Intact] / [BubbleTruncationState.Truncated] /
     *   [BubbleTruncationState.Rejected] / [BubbleTruncationState.Failed] 四选一封闭结论。
     */
    fun truncate(
        text: String,
        charBudget: Int = BubbleTruncationBudget.MAX_CHARS,
        lineBudget: Int = BubbleTruncationBudget.MAX_LINES,
        rejectAbove: Int = BubbleTruncationBudget.REJECT_ABOVE_CHARS,
    ): BubbleTruncationState {
        // 边界一：空串，连字符都没有，信号整体缺失，不补默认占位。
        if (text.isEmpty()) {
            return BubbleTruncationState.Failed(
                reason = FailureReason.EMPTY,
                detail = "正文为空串，无内容可截断",
            )
        }

        // 边界二：纯空白（空格 / 制表 / 换行），无有效内容；不拿空白串冒充完整态。
        if (text.isBlank()) {
            return BubbleTruncationState.Failed(
                reason = FailureReason.BLANK,
                detail = "正文为纯空白（${text.length} 个字符），无有效内容可截断",
            )
        }

        // 边界三：超长拒绝，不静默硬切后照算；显式拒绝并带回实际长度，交上层分段处理。
        val rejectLine = if (rejectAbove > 0) rejectAbove else BubbleTruncationBudget.REJECT_ABOVE_CHARS
        if (text.length > rejectLine) {
            return BubbleTruncationState.Rejected(
                reason = TruncationRejectReason.TOO_LONG,
                detail = "正文 ${text.length} 字超出超长拒绝线 $rejectLine，拒绝硬切，交上层分段",
                length = text.length,
            )
        }

        // 阈值兜底：≤ 0 的预算按默认值收口，避免一条都留不下的非法配置混入正常结论。
        val charLimit = if (charBudget > 0) charBudget else BubbleTruncationBudget.MAX_CHARS
        val lineLimit = if (lineBudget > 0) lineBudget else BubbleTruncationBudget.MAX_LINES

        val lineCut = lineCutOffset(text, lineLimit)
        val overChars = text.length > charLimit
        val overLines = lineCut < text.length

        // 双阈值都未超：完整态，原文上屏。
        if (!overChars && !overLines) {
            return BubbleTruncationState.Intact(text)
        }

        // 更紧的一档先触发：行边界先到记行数档，否则记字数档。
        val trigger = if (lineCut <= charLimit) TriggerKind.LINE_BUDGET else TriggerKind.CHAR_BUDGET
        val limit = minOf(lineCut, charLimit)
        val cut = cutAtBoundary(text, limit)

        return BubbleTruncationState.Truncated(
            originalText = text,
            retainedText = cut.retained,
            keptChars = cut.retained.length,
            ellipsisAt = cut.retained.length,
            cutOffset = cut.retained.length,
            trigger = trigger,
            boundary = cut.boundary,
            hardCut = cut.boundary == BoundaryKind.HARD,
        )
    }

    /**
     * 展开入口：已截断态回到完整文本并保留原截断快照；已展开态重复展开幂等，完整态原样返回。
     *
     * 拒绝态 / 失败态不持有可还原快照，请求展开落 [FailureReason.NOT_EXPANDABLE]，不静默变回完整文。
     */
    fun expand(state: BubbleTruncationState): BubbleTruncationState = when (state) {
        is BubbleTruncationState.Truncated ->
            BubbleTruncationState.Expanded(
                fullText = state.originalText,
                snapshot = state,
            )

        // 幂等：重复展开回到同一展开态与同一快照，不重复包装。
        is BubbleTruncationState.Expanded -> state

        // 本就完整，无可展开内容，原样返回。
        is BubbleTruncationState.Intact -> state

        is BubbleTruncationState.Rejected ->
            BubbleTruncationState.Failed(
                reason = FailureReason.NOT_EXPANDABLE,
                detail = "拒绝态 ${state.reason} 不可展开：${state.detail}",
            )

        is BubbleTruncationState.Failed ->
            BubbleTruncationState.Failed(
                reason = FailureReason.NOT_EXPANDABLE,
                detail = "失败态 ${state.reason} 不可展开：${state.detail}",
            )
    }

    /**
     * 收回入口：已展开态回到原截断快照；非展开态原样返回，不新造截断结论。
     */
    fun collapse(state: BubbleTruncationState): BubbleTruncationState = when (state) {
        is BubbleTruncationState.Expanded -> state.snapshot
        else -> state
    }

    // ---- 内部实现 ----

    /** 第 [lineBudget] 行结束后的偏移（换行符位置）；行数未超时返回全文长度。 */
    private fun lineCutOffset(text: String, lineBudget: Int): Int {
        var newlines = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                newlines++
                if (newlines == lineBudget) return i
            }
        }
        return text.length
    }

    /** 截断落点结果：保留段 + 边界种类；hardCut 由 [BubbleTruncationState.Truncated] 按 HARD 边界派生。 */
    private data class BoundaryCut(val retained: String, val boundary: BoundaryKind)

    /**
     * 在 [limit] 内找收口边界：句读标点后优先，其次换行边界；都找不到退硬位置切到 [limit]。
     * 句读 / 换行边界要求保留段非空，否则继续向下一档找，避免切出空段。
     */
    private fun cutAtBoundary(text: String, limit: Int): BoundaryCut {
        val safeLimit = minOf(limit, text.length)

        val ender = lastIndexOfAny(text, safeLimit, SENTENCE_ENDERS)
        if (ender >= 1) {
            return BoundaryCut(text.substring(0, ender + 1), BoundaryKind.SENTENCE_END)
        }

        val newline = lastIndexOfAny(text, safeLimit, charArrayOf('\n'))
        if (newline >= 1) {
            return BoundaryCut(text.substring(0, newline), BoundaryKind.LINE_BREAK)
        }

        return BoundaryCut(text.substring(0, safeLimit), BoundaryKind.HARD)
    }

    /** 在 [0, until) 区间内反向找最后一个命中字符的下标；未命中返回 -1。 */
    private fun lastIndexOfAny(text: String, until: Int, chars: CharArray): Int {
        for (i in (until - 1) downTo 0) {
            if (text[i] in chars) return i
        }
        return -1
    }
}
