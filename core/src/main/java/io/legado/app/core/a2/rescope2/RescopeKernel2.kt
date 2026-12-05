package io.legado.app.core.a2.rescope2

/**
 * rescope2 区间内核：[s,e) 归并、覆盖空洞检测、单调性校验、零长与反向区间收口。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 左闭右开口径；排序确定，同一组输入两次产出逐段一致（可复现）。
 */
object RescopeKernel2 {

    /** 区间长度（end - start）。 */
    fun lengthOf(iv: Rescope2Interval2): Int = iv.length

    /** 端点序是否合法（end >= start）。 */
    fun isValid(iv: Rescope2Interval2): Boolean = iv.isValid

    /**
     * 单调性校验：所有区间端点合法，且给定顺序下起点、终点均非递减。
     * 空序列视为单调（调用层是否入账由三态标记另行决定）。
     */
    fun isMonotonic(intervals: List<Rescope2Interval2>): Boolean {
        if (intervals.isEmpty()) return true
        if (intervals.any { !it.isValid }) return false
        for (i in 1 until intervals.size) {
            val prev = intervals[i - 1]
            val cur = intervals[i]
            if (cur.start < prev.start || cur.end < prev.end) return false
        }
        return true
    }

    /**
     * 域内覆盖空洞检测：在 [domainStart, domainEnd) 内找未被任何合法非零长区间覆盖的段。
     * 完全落在域外的区间被忽略；区间超出域边界按域边界收口。域端点反向时返空列表。
     */
    fun findGaps(
        intervals: List<Rescope2Interval2>,
        domainStart: Int,
        domainEnd: Int,
    ): List<Rescope2Gap2> {
        if (domainEnd < domainStart) return emptyList()
        val solid = intervals.filter { it.isValid && !it.isZero }
            .sortedWith(compareBy({ it.start }, { it.end }))
        val gaps = mutableListOf<Rescope2Gap2>()
        var cursor = domainStart
        for (iv in solid) {
            if (iv.end <= domainStart || iv.start >= domainEnd) continue
            val lo = maxOf(iv.start, domainStart)
            val hi = minOf(iv.end, domainEnd)
            if (lo > cursor) gaps.add(Rescope2Gap2(cursor, lo))
            cursor = maxOf(cursor, hi)
            if (cursor >= domainEnd) break
        }
        if (cursor < domainEnd) gaps.add(Rescope2Gap2(cursor, domainEnd))
        return gaps
    }

    /**
     * 归并主入口。
     *
     * - 端点反向（end < start）原样留存于 [Rescope2Result2.invalid]，不参与归并。
     * - 零长（start == end）按空段钳制剔除，计入 [Rescope2Result2.zeroCount]。
     * - 合法非零长按起点排序；相交段合并；端点相接（next.start == cur.end）推定并入，
     *   计入 [Rescope2Result2.assumedCount]。
     * - gaps 为原始合法非零长区间两两之间未覆盖的缝（无外域口径）。
     *
     * 标记优先级：INVALID（有反向 / 空输入）> CLAMPED（有零长）> ASSUMED（有相接推定）> PLAIN。
     */
    fun merge(raw: List<Rescope2Interval2>): Rescope2Result2 {
        if (raw.isEmpty()) {
            return Rescope2Result2(emptyList(), emptyList(), emptyList(), 0, 0, Rescope2Probe2.INVALID)
        }

        val invalid = mutableListOf<Rescope2Interval2>()
        val solid = mutableListOf<Rescope2Interval2>()
        var zeroCount = 0
        for (iv in raw) {
            when {
                iv.end < iv.start -> invalid.add(iv)
                iv.isZero -> zeroCount++
                else -> solid.add(iv)
            }
        }

        val sorted = solid.sortedWith(compareBy({ it.start }, { it.end }))

        val gaps = mutableListOf<Rescope2Gap2>()
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val cur = sorted[i]
            if (prev.end < cur.start) gaps.add(Rescope2Gap2(prev.end, cur.start))
        }

        val merged = mutableListOf<Rescope2Interval2>()
        var assumedCount = 0
        for (iv in sorted) {
            val last = merged.lastOrNull()
            if (last == null) {
                merged.add(iv)
                continue
            }
            if (iv.start <= last.end) {
                if (iv.start == last.end) assumedCount++
                merged[merged.lastIndex] = Rescope2Interval2(last.start, maxOf(last.end, iv.end))
            } else {
                merged.add(iv)
            }
        }

        val mark = when {
            invalid.isNotEmpty() -> Rescope2Probe2.INVALID
            zeroCount > 0 -> Rescope2Probe2.CLAMPED
            assumedCount > 0 -> Rescope2Probe2.ASSUMED
            else -> Rescope2Probe2.PLAIN
        }
        return Rescope2Result2(merged, gaps, invalid, zeroCount, assumedCount, mark)
    }
}
