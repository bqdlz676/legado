package io.legado.app.core.a2.window2

/**
 * 时间窗口聚合内核：固定窗 / 滑动窗布局，日 / 周对齐，跨零点切分，空窗补位计数。
 *
 * 纯计算：不读系统时钟、不联网、不做 IO、不持线程、无可变全局；区间端点由入参
 * 带入。时间口径：UTC 民用日历，一日 86400 秒，不计闰秒。本层只落窗与计数，
 * 真正的视图渲染与交互归上层接线。
 */
object WindowKernel2 {

    /** 窗口跨度硬顶：31 天；超过则夹回该上限并记 [WindowMark2.CLAMPED]。 */
    const val MAX_SPAN_SECONDS: Long = 31L * 86400L

    /**
     * 固定窗布局：等长窗口自锚点依次平铺到 [end)。
     *
     * @param spanSeconds 窗口跨度（秒）；≤0 判 INVALID
     * @param start 布局起
     * @param end 布局止（不含）
     * @param align 对齐口径；DAY/WEEK 把首窗回绕到日 / 周锚点
     */
    fun layoutFixed(spanSeconds: Long, start: Long, end: Long, align: WindowAlign2): WindowLayout2 {
        validateRange(start, end)?.let { return WindowLayout2(emptyList(), it) }
        if (spanSeconds <= 0) return WindowLayout2(emptyList(), WindowMark2.INVALID)
        val safeSpan = clampSpan(spanSeconds)
        val anchor = anchor(start, align)
        val segs = ArrayList<WindowSeg2>()
        var i = 0L
        while (true) {
            val s = anchor + i * safeSpan
            if (s >= end) break
            val e = minOf(s + safeSpan, end)
            val mark = if (safeSpan != spanSeconds) WindowMark2.CLAMPED else WindowMark2.PLAIN
            segs.add(WindowSeg2(s, e, mark))
            i++
        }
        return WindowLayout2(segs, WindowMark2.PLAIN)
    }

    /**
     * 滑动窗布局：窗口长 [spanSeconds]，每步平移 [slideSeconds]，窗口彼此可重叠。
     *
     * @param slideSeconds 步长（秒）；≤0 判 INVALID
     */
    fun layoutSliding(
        spanSeconds: Long,
        slideSeconds: Long,
        start: Long,
        end: Long,
        align: WindowAlign2,
    ): WindowLayout2 {
        validateRange(start, end)?.let { return WindowLayout2(emptyList(), it) }
        if (spanSeconds <= 0 || slideSeconds <= 0) return WindowLayout2(emptyList(), WindowMark2.INVALID)
        val safeSpan = clampSpan(spanSeconds)
        val anchor = anchor(start, align)
        val segs = ArrayList<WindowSeg2>()
        var i = 0L
        while (true) {
            val s = anchor + i * slideSeconds
            if (s >= end) break
            val e = minOf(s + safeSpan, end)
            val mark = if (safeSpan != spanSeconds) WindowMark2.CLAMPED else WindowMark2.PLAIN
            segs.add(WindowSeg2(s, e, mark))
            i++
        }
        return WindowLayout2(segs, WindowMark2.PLAIN)
    }

    /**
     * 按布局聚合事件：半开区间 [seg.start, seg.end) 内事件计入对应桶；空桶补位入列。
     *
     * - 布局 INVALID 或任一事件时刻为负：回执 INVALID，不出桶。
     * - 落在整体布局区间之外的事件裁切丢弃，计入 droppedCount，回执记 CLAMPED。
     * - 含补位空桶时回执记 ASSUMED；其余 PLAIN。
     */
    fun aggregate(events: List<Long>, layout: WindowLayout2): WindowAggregate2 {
        if (layout.mark == WindowMark2.INVALID) {
            return WindowAggregate2(emptyList(), 0, 0, WindowMark2.INVALID)
        }
        if (events.any { it < 0 }) {
            return WindowAggregate2(emptyList(), 0, 0, WindowMark2.INVALID)
        }
        val layoutStart = layout.segs.firstOrNull()?.start ?: 0L
        val layoutEnd = layout.segs.lastOrNull()?.end ?: layoutStart
        val droppedEvents = events.count { it < layoutStart || it >= layoutEnd }
        val buckets = layout.segs.mapIndexed { idx, seg ->
            val count = events.count { it >= seg.start && it < seg.end }
            WindowBucket2(idx, seg.start, seg.end, count, count == 0, seg.mark)
        }
        val padded = buckets.count { it.empty }
        val mark = when {
            droppedEvents > 0 -> WindowMark2.CLAMPED
            padded > 0 -> WindowMark2.ASSUMED
            else -> WindowMark2.PLAIN
        }
        return WindowAggregate2(buckets, padded, droppedEvents, mark)
    }

    /** 区间端点校验：起点晚于终点判 INVALID。 */
    private fun validateRange(start: Long, end: Long): WindowMark2? =
        if (start > end) WindowMark2.INVALID else null

    /** 跨度超硬顶夹回上限；未越界原样返回。 */
    private fun clampSpan(span: Long): Long = minOf(span, MAX_SPAN_SECONDS)

    /** 按对齐口径取首窗锚点。 */
    private fun anchor(start: Long, align: WindowAlign2): Long = when (align) {
        WindowAlign2.NONE -> start
        WindowAlign2.DAY -> WindowAligner2.dayStart(start)
        WindowAlign2.WEEK -> WindowAligner2.weekStart(start)
    }
}
