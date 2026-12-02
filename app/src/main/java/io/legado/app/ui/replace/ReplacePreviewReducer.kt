package io.legado.app.ui.replace

/**
 * 替换规则预览状态迁移纯函数（[ReplacePreviewState] 八态 × [ReplacePreviewEvent] 七类）。
 *
 * 为什么存在：把「选规则 → 扫正文 → 命中 / 无命中 / 拒绝 / 截断 / 失败」的迁移规则从
 * ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读
 * 时钟、不持有可变状态、不回写输入正文，可在单测里逐分支推演。在途请求靠序号判旧，迟到
 * 回包显式丢弃，不覆盖新结果。
 *
 * 〔迁移口径〕
 * - 规则模式空白 → [ReplacePreviewState.Rejected] 原因 [PreviewRejectReason.EMPTY_RULE]；
 * - 正文超 [ReplacePreviewLimits.MAX_PREVIEW_TEXT_LENGTH] → 原因 [PreviewRejectReason.TEXT_TOO_LONG]；
 * - 正则编译 / 扫描失败 → 原因 [PreviewRejectReason.INVALID_REGEX]，不按字面串兜底；
 * - 合法规则零命中 → [ReplacePreviewState.NoMatch]；命中未超上限 → [ReplacePreviewState.Matched]；
 * - 命中超 [ReplacePreviewLimits.MAX_PREVIEW_HITS] → [ReplacePreviewState.OverflowTruncated]，记真实总数；
 * - 回包序号与在途序号不符 → 旧结果迟到，保留当前态不变（竞态丢弃）。
 *
 * 〔纯度边界〕本件只做预览归类与命中切片；不执行替换、不接导出、不碰 Compose。替换串的
 * JS 求值、超时中断等运行期能力归 `ui/replace/edit/ReplacePreview`，本件不引用其符号。
 */
object ReplacePreviewReducer {

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；旧结果迟到时原样返回当前态
     */
    fun reduce(
        state: ReplacePreviewState,
        event: ReplacePreviewEvent,
    ): ReplacePreviewState = when (event) {
        is ReplacePreviewEvent.Reset -> ReplacePreviewState.Idle
        is ReplacePreviewEvent.RuleChanged -> ReplacePreviewState.AwaitingPreview(event.rule)
        is ReplacePreviewEvent.PreviewStarted -> onPreviewStarted(state, event.requestId)
        is ReplacePreviewEvent.PreviewRequested -> onPreviewRequested(state, event.text)
        is ReplacePreviewEvent.PreviewSucceeded -> onSucceeded(state, event)
        is ReplacePreviewEvent.PreviewRejected -> onRejected(state, event)
        is ReplacePreviewEvent.PreviewFailed -> onFailed(state, event)
    }

    /**
     * 同步扫描归类：纯函数，输入规则与正文，输出终端态；预览只算不写，入参正文不被修改。
     *
     * @param rule 待预览规则
     * @param text 待扫描正文（只读）
     * @return 命中 / 无命中 / 拒绝 / 截断之一的终端态
     */
    fun evaluate(rule: PreviewRule, text: String): ReplacePreviewState {
        if (rule.pattern.isBlank()) {
            return ReplacePreviewState.Rejected(rule, PreviewRejectReason.EMPTY_RULE)
        }
        if (text.length > ReplacePreviewLimits.MAX_PREVIEW_TEXT_LENGTH) {
            return ReplacePreviewState.Rejected(rule, PreviewRejectReason.TEXT_TOO_LONG)
        }
        val hits = if (rule.isRegex) {
            regexSegments(rule.pattern, text) ?: return ReplacePreviewState.Rejected(
                rule,
                PreviewRejectReason.INVALID_REGEX,
            )
        } else {
            literalSegments(rule.pattern, text)
        }
        if (hits.isEmpty()) {
            return ReplacePreviewState.NoMatch(rule)
        }
        if (hits.size > ReplacePreviewLimits.MAX_PREVIEW_HITS) {
            return ReplacePreviewState.OverflowTruncated(
                rule = rule,
                segments = hits.take(ReplacePreviewLimits.MAX_PREVIEW_HITS),
                hitCount = hits.size,
            )
        }
        return ReplacePreviewState.Matched(rule, hits, hits.size, truncated = false)
    }

    /** 待预览态发起扫描进入预览中；其余态（含空闲）不被本事件拉起，原样保留。 */
    private fun onPreviewStarted(
        state: ReplacePreviewState,
        requestId: Long,
    ): ReplacePreviewState {
        val awaiting = state as? ReplacePreviewState.AwaitingPreview ?: return state
        return ReplacePreviewState.Previewing(awaiting.rule, requestId)
    }

    /** 提交正文：规则不可知落失败态；规则可得则当场归类。 */
    private fun onPreviewRequested(
        state: ReplacePreviewState,
        text: String,
    ): ReplacePreviewState {
        val rule = state.rule ?: return ReplacePreviewState.Failed(
            rule = null,
            message = "未选定规则",
        )
        return evaluate(rule, text)
    }

    /**
     * 成功回包：仅在预览中且序号匹配时采纳；序号不符或不在途即旧结果迟到，保留当前态。
     * 采纳后按总数判常规命中或超量截断。
     */
    private fun onSucceeded(
        state: ReplacePreviewState,
        event: ReplacePreviewEvent.PreviewSucceeded,
    ): ReplacePreviewState {
        val previewing = state as? ReplacePreviewState.Previewing ?: return state
        if (previewing.requestId != event.requestId) return state
        val capped = event.segments.take(ReplacePreviewLimits.MAX_PREVIEW_HITS)
        return if (event.totalHits > ReplacePreviewLimits.MAX_PREVIEW_HITS) {
            ReplacePreviewState.OverflowTruncated(previewing.rule, capped, event.totalHits)
        } else {
            ReplacePreviewState.Matched(
                rule = previewing.rule,
                segments = capped,
                hitCount = event.totalHits,
                truncated = event.truncated,
            )
        }
    }

    /** 拒绝回包：序号匹配落拒绝态；迟到回包原样保留。 */
    private fun onRejected(
        state: ReplacePreviewState,
        event: ReplacePreviewEvent.PreviewRejected,
    ): ReplacePreviewState {
        val previewing = state as? ReplacePreviewState.Previewing ?: return state
        if (previewing.requestId != event.requestId) return state
        return ReplacePreviewState.Rejected(previewing.rule, event.reason)
    }

    /** 失败回包：序号匹配落失败态；迟到回包原样保留。 */
    private fun onFailed(
        state: ReplacePreviewState,
        event: ReplacePreviewEvent.PreviewFailed,
    ): ReplacePreviewState {
        val previewing = state as? ReplacePreviewState.Previewing ?: return state
        if (previewing.requestId != event.requestId) return state
        return ReplacePreviewState.Failed(previewing.rule, event.message)
    }

    /** 字面串扫描：非重叠顺序命中，元字符按普通字符处理。 */
    private fun literalSegments(pattern: String, text: String): List<PreviewSegment> {
        val segments = mutableListOf<PreviewSegment>()
        var index = 0
        while (index <= text.length) {
            val start = text.indexOf(pattern, index)
            if (start < 0) break
            val end = start + pattern.length
            segments.add(
                PreviewSegment(
                    start = start,
                    end = end,
                    matchedText = text.substring(start, end),
                ),
            )
            index = end
        }
        return segments
    }

    /** 正则扫描：编译或扫描期任何异常都归为非法正则；返回 `null` 交拒绝态归类。 */
    private fun regexSegments(pattern: String, text: String): List<PreviewSegment>? =
        runCatching {
            pattern.toRegex().findAll(text).map { match ->
                PreviewSegment(
                    start = match.range.first,
                    end = match.range.last + 1,
                    matchedText = match.value,
                )
            }.toList()
        }.getOrNull()
}
