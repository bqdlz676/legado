package io.legado.app.ui.highlight

import io.legado.app.ui.highlight.HighlightMergeLimits.DEFAULT_GAP_TOLERANCE
import io.legado.app.ui.highlight.HighlightMergeLimits.MAX_INTERVAL_COUNT
import io.legado.app.ui.highlight.HighlightMergePlan.Merged
import io.legado.app.ui.highlight.HighlightMergePlan.Separate

/**
 * 同章同色划线区间归并裁决器：纯函数内核，零平台依赖。
 *
 * 为什么存在：把「前置校验 → 确定性定序 → 同章同色贪心成段 → 段内归集」从 ViewModel 抽成
 * 无状态纯函数；同一输入两次调用逐字段一致，不读时钟、不抛运行时异常、不就地改动入参列表。
 * 状态模型与分支定义见 [HighlightMergePlan]。
 *
 * 〔归并口径〕
 * - 可并入：同章、同色，且下一条起下标 ≤ 当前段止下标 + 间隙容差；重叠区间同样满足。
 * - 跨章：章节下标不同一律另起一段，即使区间首尾相接也不跨章合并。
 * - 异色：色档 token 不同一律另起一段，不按优先级互相压盖。
 * - 定序：先按章节下标、再按起下标、止下标、标识字典序升序，稳定排序；不依赖输入原序或 hash 序。
 * - 纯度边界：本件不接持久化、不碰排版引擎与视图对象；缺口回填、落库与 UI 提示由外层接线。
 */
object HighlightMergePlanner {

    /**
     * 归并入口：空集闸 → 条数闸 → 区间口径闸 → 确定性定序 → 贪心成段 → 三态出结果。
     *
     * @param intervals 待归并区间列表（顺序任意，入口内按确定性键重排；不就地改动本列表）
     * @param gapTolerance 相邻间隙容差（字符）；默认 [DEFAULT_GAP_TOLERANCE]，负值按 0 处理
     * @param intervalLimit 区间条数上限；默认 [MAX_INTERVAL_COUNT]，超限整批拒绝
     */
    fun plan(
        intervals: List<HighlightSpanInterval>,
        gapTolerance: Int = DEFAULT_GAP_TOLERANCE,
        intervalLimit: Int = MAX_INTERVAL_COUNT,
    ): HighlightMergePlan {
        val tolerance = gapTolerance.coerceAtLeast(0)

        if (intervals.isEmpty()) {
            return EmptyIntervals(
                code = HighlightMergeRejectReason.EMPTY_INTERVALS,
                reason = "区间列表为空，无可归并的划线区间",
                offendingIds = emptyList(),
            )
        }

        if (intervals.size > intervalLimit) {
            return OverLimit(
                code = HighlightMergeRejectReason.OVER_LIMIT,
                reason = "区间 ${intervals.size} 条超过上限 $intervalLimit",
                offendingIds = emptyList(),
                received = intervals.size,
                limit = intervalLimit,
            )
        }

        intervals.firstOrNull { it.start < 0 || it.end < 0 }?.let { bad ->
            return IntervalNegative(
                code = HighlightMergeRejectReason.INTERVAL_NEGATIVE,
                reason = "区间「${bad.id}」下标为负：[${bad.start},${bad.end})，字符偏移必须非负",
                offendingIds = listOf<String>(bad.id),
                start = bad.start,
                end = bad.end,
            )
        }

        intervals.firstOrNull { it.start > it.end }?.let { bad ->
            return IntervalReversed(
                code = HighlightMergeRejectReason.INTERVAL_REVERSED,
                reason = "区间「${bad.id}」起止倒序：起 ${bad.start} > 止 ${bad.end}，无法判定相邻关系",
                offendingIds = listOf<String>(bad.id),
                start = bad.start,
                end = bad.end,
            )
        }

        // 归一升序清单（供 Merged.orderedIntervals 回显对账）：章节 → 起 → 止 → 标识。
        val orderedIntervals = intervals.sortedWith(
            compareBy({ it.chapterIndex }, { it.start }, { it.end }, { it.id }),
        )

        // 先按「章 + 色档」分组：异色 / 跨章区间在序上可能穿插，直接贪心会打断同色相邻段。
        // 组序按各组首现次序保留；组内再按确定键排序后贪心相邻归并。
        val groupKeys = LinkedHashMap<Pair<Int, String>, MutableList<HighlightSpanInterval>>()
        intervals.forEach { interval ->
            val key = interval.chapterIndex to interval.colorToken
            groupKeys.getOrPut(key) { mutableListOf() } += interval
        }

        val segments = mutableListOf<HighlightMergedSegment>()
        val buffer = mutableListOf<HighlightSpanInterval>()

        fun flushBuffer() {
            if (buffer.isEmpty()) return
            segments += buildSegment(buffer)
            buffer.clear()
        }

        groupKeys.values.forEach { group ->
            val sortedGroup = group.sortedWith(
                compareBy({ it.start }, { it.end }, { it.id }),
            )
            for (interval in sortedGroup) {
                val last = buffer.lastOrNull()
                when {
                    last == null -> buffer += interval
                    interval.start <= segmentEnd(buffer) + tolerance -> buffer += interval
                    else -> {
                        flushBuffer()
                        buffer += interval
                    }
                }
            }
            flushBuffer()
        }

        // 段序按确定键归排：色档优先级降序 → 章节升序 → 起点升序；不依赖输入首现次序或 hash 序。
        val orderedSegments = segments.sortedWith(
            compareByDescending<HighlightMergedSegment> { tierRankOf(it.colorToken) }
                .thenBy { it.chapterIndex }
                .thenBy { it.start },
        )

        return if (orderedSegments.size == intervals.size) {
            Separate(
                segments = orderedSegments,
                reason = "相邻划线均超出容差、分属不同章或色档不同，无可并入段",
            )
        } else {
            Merged(
                segments = orderedSegments,
                mergedCount = intervals.size - orderedSegments.size,
                orderedIntervals = orderedIntervals,
            )
        }
    }

    /** 色档优先级序位：与 [HighlightBlendLimits.TIER_TABLE] 同口径，数值大者在前；未登记档记 0。 */
    private fun tierRankOf(colorToken: String): Int =
        HighlightBlendLimits.TIER_TABLE.firstOrNull { it.key == colorToken }?.rank ?: 0

    /** 当前缓冲段的止下标 = 段内最大止下标；重叠并入后段终点随之后延。 */
    private fun segmentEnd(buffer: List<HighlightSpanInterval>): Int = buffer.maxOf { it.end }

    /** 段内归集：章节与起止取段内极值，色档取段内统一值；原始标识逐条保留，不丢条目。 */
    private fun buildSegment(buffer: List<HighlightSpanInterval>): HighlightMergedSegment =
        HighlightMergedSegment(
            chapterIndex = buffer.first().chapterIndex,
            start = buffer.minOf { it.start },
            end = buffer.maxOf { it.end },
            colorToken = buffer.first().colorToken,
            sourceIds = buffer.map { it.id },
        )
}
