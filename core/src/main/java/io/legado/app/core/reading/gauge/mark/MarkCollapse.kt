package io.legado.app.core.reading.gauge.mark

import io.legado.app.core.reading.gauge.tick.TickPlace
import io.legado.app.core.reading.gauge.tick.TickRange

/**
 * 章界合并：刻度过密时按像素最小间距合并相邻章界；首尾与已读章一律保留。
 *
 * 〔口径〕
 * - 入参须按位置升序；非法标记先滤除，不参与合并。
 * - 首标记、末标记、已读标记无条件保留；其余未读标记与上一条保留标记的像素间距
 *   小于 [minGapPx] 即并入（丢弃），达到或超过间距才留下。
 * - 最小间距非有限或负值钳到 0；间距 0 时只去同位重复，不丢合法未读章。
 * - 合并不改标记自身字段，只调整保留集合；输出仍按原升序。
 */
object MarkCollapse {

    fun collapse(marks: List<ChapterMark>, minGapPx: Double, range: TickRange): List<ChapterMark> {
        val valid = marks.filter { it.valid }
        if (valid.size <= 2) return valid
        val gap = if (minGapPx.isFinite()) Math.max(0.0, minGapPx) else 0.0

        val out = ArrayList<ChapterMark>()
        for ((index, mark) in valid.withIndex()) {
            val isFirst = index == 0
            val isLast = index == valid.lastIndex
            if (isFirst || isLast || mark.read) {
                out.add(mark)
                continue
            }
            val last = out.lastOrNull()
            // 保留条件：与上一条保留标记不能落在同一像素（间距恒 > 0），且间距达到门槛。
            // 少掉前半条会在 gap = 0 时把同位重复也留下，与 KDoc「间距 0 只去同位重复」相悖。
            val keep = last == null || pixelGap(last, mark, range).let { it > 0.0 && it >= gap }
            if (keep) out.add(mark)
        }
        return out
    }

    private fun pixelGap(a: ChapterMark, b: ChapterMark, range: TickRange): Double =
        Math.abs(TickPlace.place(b.position, range) - TickPlace.place(a.position, range))
}
