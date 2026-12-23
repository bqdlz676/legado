package io.legado.app.core.stats.aggregate

import io.legado.app.core.stats.model.ReadingSpan
import kotlin.math.max
import kotlin.math.min

/**
 * 阅读区间归并器：把陆续上报的区间去重合并成一段段连续阅读记录。
 *
 * 合并口径：新书入表后逐条与已存区间比对，同书且空当 ≤ 60 秒（默认）即并为一段——
 * 新区间取两端最小 / 最大边界，字数累加；并入后继续与其余已存区间比对，避免三段首尾相
 * 接却只并了两段的链式遗漏。不同书、空当超限的区间各自独立保留。
 *
 * 纯度：不读时钟、不碰 IO、不打日志、不引随机；入参区间不变性由上层保证，本件只在内部
 * 副本上归并，[spans] 返回的是按起点升序的新列表。
 */
class SpanAggregator {

    /** 内部归并副本；外部拿不到引用，出口一律重新排序返回。 */
    private val pending = mutableListOf<ReadingSpan>()

    /**
     * 上报一条区间。可并则并入既有段，否则原样入表。
     */
    fun add(span: ReadingSpan) {
        var incoming = span
        val keep = mutableListOf<ReadingSpan>()
        for (existing in pending) {
            if (existing.mergeable(incoming)) {
                incoming = ReadingSpan(
                    bookId = existing.bookId,
                    startMs = min(existing.startMs, incoming.startMs),
                    endMs = max(existing.endMs, incoming.endMs),
                    chars = existing.chars + incoming.chars,
                )
            } else {
                keep.add(existing)
            }
        }
        pending.clear()
        pending.addAll(keep)
        pending.add(incoming)
    }

    /**
     * 出口区间列表：按 [ReadingSpan.startMs] 升序；返回新列表，内部副本不外露。
     */
    fun spans(): List<ReadingSpan> = pending.sortedBy { it.startMs }

    /**
     * 全部区间时长合计（毫秒）。倒置 / 零时长区间由 [ReadingSpan.durationMs] 归 0，不计负时长。
     */
    fun totalMs(): Long = pending.sumOf { it.durationMs }
}
