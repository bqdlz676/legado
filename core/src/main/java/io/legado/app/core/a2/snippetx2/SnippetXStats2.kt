package io.legado.app.core.a2.snippetx2

/**
 * 片段高亮画像只读快照。
 *
 * 为什么按动作分项计数：上层要对账「入账区间几条、合并后几条、正文转义几处、
 * 推定 / 钳制 / 非法各几处」，混在一个总数里无法定位兜底环节。
 *
 * @param rounds 入账轮次
 * @param rangeCount 回执入账的有效区间数（合并后）
 * @param mergedCount 叠加并后保留的段数
 * @param escapedCount 正文侧转义处数
 * @param assumedCount 推定态条数（预留档位）
 * @param clampedCount 钳制态条数（区间越界夹回）
 * @param invalidCount 非法态条数（空文本 / 全区间夹空）
 */
data class SnippetXStats2(
    val rounds: Int,
    val rangeCount: Int,
    val mergedCount: Int,
    val escapedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: SnippetXStats2 = SnippetXStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            rangeCount: Int,
            mergedCount: Int,
            escapedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): SnippetXStats2 = SnippetXStats2(
            rounds = rounds,
            rangeCount = rangeCount,
            mergedCount = mergedCount,
            escapedCount = escapedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：高亮回执就地上报，取 [snapshot] 冻结一帧上报。
 * 累加器为实例持有状态，不挂全局单例，跨链路不串账。
 */
class SnippetXStats2Recorder {

    private var rounds = 0
    private var rangeCount = 0
    private var mergedCount = 0
    private var escapedCount = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: MarkX2) {
        when (mark) {
            MarkX2.ASSUMED -> assumed++
            MarkX2.CLAMPED -> clamped++
            MarkX2.INVALID -> invalid++
            MarkX2.PLAIN -> Unit
        }
    }

    /** 上报一次标记插入回执。 */
    fun recordResult(result: MarkedX2) {
        rounds++
        rangeCount += result.rangeCount
        escapedCount += result.escapedCount
        bump(result.mark)
    }

    /** 上报一次叠加并结果；按合并后保留段数入账。 */
    fun recordMerge(merged: List<XRange2>) {
        rounds++; mergedCount += merged.size
        merged.forEach { bump(it.mark) }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SnippetXStats2 = SnippetXStats2.snapshot(
        rounds = rounds,
        rangeCount = rangeCount,
        mergedCount = mergedCount,
        escapedCount = escapedCount,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
