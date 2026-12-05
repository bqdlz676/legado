package io.legado.app.core.a2.sweep2

/**
 * sweep2 扫描线内核：事件点排序与去重、并发计数峰值与峰值时刻、最少颜色数贪心、同刻稳定性。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 排序键确定：point 升序 → 同点 END 先于 START → 同类按区间下标升序；同一输入两次结果一致。
 */
object SweepKernel2 {

    /** 为合法非零长区间构造进入 / 离开事件；非法与零长不产事件。 */
    fun buildEvents(intervals: List<Sweep2Interval2>): List<Sweep2Event2> {
        val events = mutableListOf<Sweep2Event2>()
        for ((idx, iv) in intervals.withIndex()) {
            if (!iv.isValid || iv.isZero) continue
            events.add(Sweep2Event2(iv.start, Sweep2EventKind2.START, idx))
            events.add(Sweep2Event2(iv.end, Sweep2EventKind2.END, idx))
        }
        return sortEvents(events)
    }

    /**
     * 事件排序：point 升序；同点 END 先于 START；同类按区间下标升序（稳定、确定）。
     */
    fun sortEvents(events: List<Sweep2Event2>): List<Sweep2Event2> =
        events.sortedWith(
            compareBy(
                { it.point },
                { it.kind.ordinal },
                { it.intervalIndex },
            ),
        )

    /** 事件点去重升序列表。 */
    fun distinctPoints(events: List<Sweep2Event2>): List<Int> =
        events.map { it.point }.distinct().sorted()

    /**
     * 并发峰值扫描：逐事件点结算，记录最大并发深度与达到该深度的全部时刻。
     * 同一点先出后进；峰值并列时全部时刻留存，最早者居首。
     */
    fun peak(intervals: List<Sweep2Interval2>): Sweep2Peak2 {
        val events = buildEvents(intervals)
        var depth = 0
        var maxDepth = 0
        val peakPoints = LinkedHashSet<Int>()
        var i = 0
        while (i < events.size) {
            val point = events[i].point
            while (i < events.size && events[i].point == point) {
                when (events[i].kind) {
                    Sweep2EventKind2.END -> depth--
                    Sweep2EventKind2.START -> depth++
                }
                i++
            }
            when {
                depth > maxDepth -> {
                    maxDepth = depth
                    peakPoints.clear()
                    peakPoints.add(point)
                }
                depth == maxDepth -> peakPoints.add(point)
            }
        }
        return Sweep2Peak2(maxDepth, peakPoints.sorted())
    }

    /**
     * 区间着色贪心：按起点扫描，释放已结束区间后，分配未被活跃区间占用的最小颜色。
     * 左闭右开口径：end == start 的相接区间不冲突。颜色编号从 1 起；非法 / 零长区间记 0。
     * 最少颜色数等于最大并发深度。
     */
    fun minColors(intervals: List<Sweep2Interval2>): Sweep2Color2 {
        val colors = IntArray(intervals.size)
        val solid = intervals.indices
            .filter { intervals[it].isValid && !intervals[it].isZero }
            .sortedWith(compareBy({ intervals[it].start }, { intervals[it].end }))

        val active = mutableListOf<Pair<Int, Int>>() // end to color
        for (idx in solid) {
            val iv = intervals[idx]
            active.removeAll { it.first <= iv.start }
            val used = active.map { it.second }.toSet()
            var color = 1
            while (color in used) color++
            active.add(iv.end to color)
            colors[idx] = color
        }
        val minColors = if (colors.isEmpty()) 0 else colors.max()
        return Sweep2Color2(colors.toList(), minColors)
    }

    /**
     * 扫描主入口：事件 / 峰值 / 着色 / 非法与零长标注一并回执。
     *
     * 标记优先级：INVALID（有反向 / 空输入）> CLAMPED（有零长）> ASSUMED（峰值并列多时刻）> PLAIN。
     */
    fun analyze(intervals: List<Sweep2Interval2>): Sweep2Result2 {
        if (intervals.isEmpty()) {
            return Sweep2Result2(
                events = emptyList(),
                distinctPoints = emptyList(),
                peak = Sweep2Peak2(0, emptyList()),
                coloring = Sweep2Color2(emptyList(), 0),
                zeroCount = 0,
                invalid = emptyList(),
                mark = Sweep2Probe2.INVALID,
            )
        }

        val invalid = intervals.filter { !it.isValid }
        val zeroCount = intervals.count { it.isValid && it.isZero }
        val events = buildEvents(intervals)
        val points = distinctPoints(events)
        val peak = peak(intervals)
        val coloring = minColors(intervals)

        val mark = when {
            invalid.isNotEmpty() -> Sweep2Probe2.INVALID
            zeroCount > 0 -> Sweep2Probe2.CLAMPED
            peak.atPoints.size > 1 -> Sweep2Probe2.ASSUMED
            else -> Sweep2Probe2.PLAIN
        }
        return Sweep2Result2(events, points, peak, coloring, zeroCount, invalid, mark)
    }
}
