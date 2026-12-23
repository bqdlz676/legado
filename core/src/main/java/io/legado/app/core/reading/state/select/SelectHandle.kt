package io.legado.app.core.reading.state.select

/** 拖动柄归属：起点柄 / 终点柄。 */
enum class Handle {
    START,
    END
}

/**
 * 起止柄拖动：先越界钳回章界，再吸附到最近词界；起止交叉自动交换。
 *
 * 〔口径〕
 * - chapterLength 章长，落点钳在 [0, chapterLength]；boundaries 为已排序词界偏移（含 0 与章长）。
 * - 吸附取最近词界；距离并列时取较小偏移（确定性，不依赖遍历序）。
 * - 拖动后若 start > end，两端整体交换，保证落位区间 start ≤ end。
 * - 词界表为空时不吸附，仅做章界钳回。
 */
class SelectHandle(
    private val chapterIndex: Int,
    start: Int,
    end: Int,
    chapterLength: Int,
) {
    private val length: Int = chapterLength.coerceAtLeast(0)
    private var start: Int = start.coerceIn(0, length)
    private var end: Int = end.coerceIn(0, length)

    /** 当前落位区间（归一化后）。 */
    fun range(): TextRange = TextRange.of(chapterIndex, start, end)

    /**
     * 拖动 [handle] 到原始偏移 [rawPos]：钳章界 → 吸词界 → 交叉交换。
     * @return 拖动后的归一化区间。
     */
    fun drag(handle: Handle, rawPos: Int, boundaries: List<Int>): TextRange {
        val clamped = rawPos.coerceIn(0, length)
        val snapped = snap(clamped, boundaries)
        when (handle) {
            Handle.START -> start = snapped
            Handle.END -> end = snapped
        }
        if (start > end) {
            val t = start
            start = end
            end = t
        }
        return range()
    }

    /** 最近词界吸附；并列取小偏移；空表回原值。 */
    private fun snap(pos: Int, boundaries: List<Int>): Int {
        if (boundaries.isEmpty()) return pos
        var best = boundaries[0]
        var bestDist = abs(best - pos)
        for (b in boundaries) {
            val d = abs(b - pos)
            if (d < bestDist || (d == bestDist && b < best)) {
                best = b
                bestDist = d
            }
        }
        return best
    }

    private fun abs(v: Int): Int = if (v < 0) -v else v
}
