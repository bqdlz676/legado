package io.legado.app.ui.highlight

/**
 * 跨页高亮续接偏移换算器：纯函数、零平台依赖（无 Android、无协程、无 IO），只做前置校验、
 * 偏移换算、页界夹取与残留标记。
 *
 * 为什么存在：同一段高亮被排版切成跨页片段后，落在源页尾部的段需要把字符偏移换算到下一页页首，
 * 越过目标页页界的部分必须夹取到页界、越界字符显式记账；把「六类边界 → 换算 → 夹取 → 残留判定」
 * 从 ViewModel 与排版回调抽成无状态纯函数，同一输入两次调用逐字段一致（幂等），可在单测里逐分支推演。
 *
 * 〔换算口径〕
 * - 续接段从目标页页首起笔：目标页区间下界恒为 0；
 * - 原始续接长度 = 源页段长度 sourceEnd - sourceStart；
 * - 目标页上界 = min(原始长度, targetLength)，越界部分记为夹取量；
 * - 夹取后长度为 0 → [CrossPageOffsetRejectReason.EMPTY_AFTER_CLAMP]；
 * - 原始长度 > 目标页总长 → [CrossPageOffsetState.Mapped.continuesToNext] = true，
 *   残留归后续页裁决，本件不补页、不猜下一页落点。
 *
 * 〔校验顺序〕源页空 → 目标页空 → 偏移倒挂 → 偏移越界 → 段数超限 → 夹取后为空；
 * 前一类命中即返回对应拒绝态，不继续后段计算。
 *
 * 〔纯度边界〕本件不接持久化、不碰排版引擎与视图对象；缺口页回填、落库与 UI 提示由外层接线。
 * 片段集合并、页码定序与连续性核对归 [CrossPageHighlightMerger]，单章区间落档裁决归
 * [HighlightSpanResolver]，批量换色归 [HighlightBulkRecolor]，本件不引用其符号。
 */
object CrossPageOffsetResolver {

    /**
     * 请求入口：把 [request] 交给纯函数换算路径；机器不持有可变状态，不就地改动请求。
     */
    fun resolve(request: CrossPageOffsetRequest): CrossPageOffsetState = resolve(
        sourceStart = request.sourceStart,
        sourceEnd = request.sourceEnd,
        sourceLength = request.sourceLength,
        targetLength = request.targetLength,
        segmentCount = request.segmentCount,
    )

    /**
     * 直调入口：前置校验 → 换算 → 页界夹取 → 残留标记。
     *
     * @param sourceStart 源页段内起始偏移（含）。
     * @param sourceEnd 源页段内结束偏移（不含）。
     * @param sourceLength 源页正文总长。
     * @param targetLength 续接目标页正文总长。
     * @param segmentCount 本高亮已覆盖的跨页段数。
     */
    fun resolve(
        sourceStart: Int,
        sourceEnd: Int,
        sourceLength: Int,
        targetLength: Int,
        segmentCount: Int,
    ): CrossPageOffsetState {
        validate(sourceStart, sourceEnd, sourceLength, targetLength, segmentCount)?.let { return it }

        val rawLength = sourceEnd - sourceStart
        val clampedEnd = minOf(rawLength, targetLength)
        val clampAmount = maxOf(0, rawLength - targetLength)
        val clampedLength = clampedEnd

        if (clampedLength == 0) {
            return rejected(
                CrossPageOffsetRejectReason.EMPTY_AFTER_CLAMP,
                "夹取后目标页区间长度为 0：源段 [$sourceStart,$sourceEnd)，目标页总长 $targetLength",
            )
        }

        return CrossPageOffsetState.Mapped(
            targetStart = 0,
            targetEnd = clampedEnd,
            sourceStart = sourceStart,
            sourceEnd = sourceEnd,
            rawContinuationLength = rawLength,
            clampedLength = clampedLength,
            clampAmount = clampAmount,
            continuesToNext = rawLength > targetLength,
            segmentCount = segmentCount,
        )
    }

    /** 前置校验：按固定顺序六类边界；通过返回 null，否则返回对应拒绝分支。 */
    private fun validate(
        sourceStart: Int,
        sourceEnd: Int,
        sourceLength: Int,
        targetLength: Int,
        segmentCount: Int,
    ): CrossPageOffsetState.Rejected? {
        if (sourceLength <= 0) {
            return rejected(
                CrossPageOffsetRejectReason.SOURCE_PAGE_EMPTY,
                "源页总长为 $sourceLength，无可承载正文",
            )
        }
        if (targetLength <= 0) {
            return rejected(
                CrossPageOffsetRejectReason.TARGET_PAGE_EMPTY,
                "目标页总长为 $targetLength，无法承载续接段",
            )
        }
        if (sourceEnd < sourceStart) {
            return rejected(
                CrossPageOffsetRejectReason.OFFSET_REVERSED,
                "起止偏移倒挂：[$sourceStart,$sourceEnd)",
            )
        }
        if (sourceStart < 0 || sourceEnd > sourceLength) {
            return rejected(
                CrossPageOffsetRejectReason.OFFSET_OUT_OF_SOURCE,
                "偏移 [$sourceStart,$sourceEnd) 超出源页长度 $sourceLength",
            )
        }
        if (segmentCount > CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS) {
            return rejected(
                CrossPageOffsetRejectReason.SEGMENT_OVER_LIMIT,
                "跨页段数 $segmentCount 超过上限 ${CrossPageOffsetLimits.MAX_CROSS_PAGE_SEGMENTS}",
            )
        }
        return null
    }

    /** 构造拒绝状态：原因码 + 人读明细，不回退默认换算结果。 */
    private fun rejected(
        reason: CrossPageOffsetRejectReason,
        detail: String,
    ): CrossPageOffsetState.Rejected = CrossPageOffsetState.Rejected(reason, detail)
}
