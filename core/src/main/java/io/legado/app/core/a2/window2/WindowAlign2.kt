package io.legado.app.core.a2.window2

import java.time.LocalDate

/**
 * 对齐辅助件：日 / 周锚点回绕、跨零点切分口径集中在此，窗口内核只做平铺与计数。
 *
 * 为什么单拆：自然日边界与周一起算在固定窗、滑动窗、跨夜切分三处重复出现；口径
 * 散点容易一处按周日出一周、一处按周一，故收口为纯函数。
 */
internal object WindowAligner2 {

    /** 一日秒数：纯算口径，不计闰秒。 */
    const val SECONDS_PER_DAY: Long = 86400L

    /** 时刻所在自然日 00:00:00Z 锚点。 */
    fun dayStart(epoch: Long): Long = Math.floorDiv(epoch, SECONDS_PER_DAY) * SECONDS_PER_DAY

    /** 时刻所在周的周一 00:00:00Z 锚点；周一为一周起点。 */
    fun weekStart(epoch: Long): Long {
        val date = LocalDate.ofEpochDay(Math.floorDiv(epoch, SECONDS_PER_DAY))
        val mondayOffset = date.dayOfWeek.value - 1 // Mon=1..Sun=7 → 0..6
        return dayStart(epoch) - mondayOffset.toLong() * SECONDS_PER_DAY
    }

    /**
     * 跨零点切分：按自然日边界把一段长区间切成半开子段；非法区间原样回单段。
     */
    fun splitMidnight(seg: WindowSeg2): List<WindowSeg2> {
        if (seg.mark == WindowMark2.INVALID) return listOf(seg)
        val out = ArrayList<WindowSeg2>()
        var cursor = seg.start
        while (cursor < seg.end) {
            val dayEnd = dayStart(cursor) + SECONDS_PER_DAY
            val chunkEnd = minOf(dayEnd, seg.end)
            out.add(WindowSeg2(cursor, chunkEnd, seg.mark))
            cursor = chunkEnd
        }
        return out
    }
}
