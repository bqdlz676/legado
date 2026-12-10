package io.legado.app.core.a2.mark2

/**
 * 轻标记画像只读快照。
 *
 * 为什么标题 / 无序 / 有序 / 引用 / 转义分列：上层排版要按标记种类分别搭块，
 * 混计会丢失「哪一类标记各有多少行」的调度依据。
 *
 * @param rounds 累计解析行数
 * @param headingCount 标题行数
 * @param ulCount 无序列表行数
 * @param olCount 有序列表行数
 * @param quoteCount 引用块行数
 * @param escapedCount 转义行数
 * @param invalidCount 非法标记行数
 * @param assumedCount 推定条目数（全角字形归并）
 * @param clampedCount 钳制条目数（标题等级越界钳到六级）
 */
data class MarkStats2(
    val rounds: Int,
    val headingCount: Int,
    val ulCount: Int,
    val olCount: Int,
    val quoteCount: Int,
    val escapedCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: MarkStats2 = MarkStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            headingCount: Int,
            ulCount: Int,
            olCount: Int,
            quoteCount: Int,
            escapedCount: Int,
            invalidCount: Int,
            assumedCount: Int,
            clampedCount: Int,
        ): MarkStats2 = MarkStats2(
            rounds = rounds,
            headingCount = headingCount,
            ulCount = ulCount,
            olCount = olCount,
            quoteCount = quoteCount,
            escapedCount = escapedCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
        )
    }
}

/**
 * 可变累加器：逐行回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨行互不串账。
 */
class MarkStats2Recorder {

    private var rounds = 0
    private var headingCount = 0
    private var ulCount = 0
    private var olCount = 0
    private var quoteCount = 0
    private var escapedCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var clampedCount = 0

    /** 上报一行解析结果，按种类分列累计。 */
    fun record(line: MarkLine2) {
        rounds++
        when (line.kind) {
            LineKind2.HEADING -> headingCount++
            LineKind2.UL_ITEM -> ulCount++
            LineKind2.OL_ITEM -> olCount++
            LineKind2.QUOTE -> quoteCount++
            LineKind2.ESCAPED -> escapedCount++
            LineKind2.PLAIN -> Unit
        }
        when (line.mark) {
            MarkMark2.INVALID -> invalidCount++
            MarkMark2.ASSUMED -> assumedCount++
            MarkMark2.CLAMPED -> clampedCount++
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MarkStats2 = MarkStats2.snapshot(
        rounds = rounds,
        headingCount = headingCount,
        ulCount = ulCount,
        olCount = olCount,
        quoteCount = quoteCount,
        escapedCount = escapedCount,
        invalidCount = invalidCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
    )
}
