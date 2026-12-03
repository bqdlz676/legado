package io.legado.app.core.text.layout.floatbox

/**
 * 一行内绕开所有占位后的可用水平段。
 *
 * 坐标口径：x ∈ [0, pageWidth]；[xStart] ≤ [xEnd]，空段宽记 0，不产出负宽段。
 */
data class FlowSegment(
    val y: Float,
    val xStart: Float,
    val xEnd: Float,
) {
    /** 段内可用宽；零宽段不参与落版适配。 */
    val width: Float get() = (xEnd - xStart).coerceAtLeast(0f)
}

/**
 * 绕排路径：给定版心宽，逐行计算被占位切开的可用段。
 *
 * 〔相交口径〕占位纵向覆盖某行 y，当且仅当 [FloatRect.y] ≤ y < [FloatRect.bottom]
 * （半开区间，行高线上的归属不重复计算）。同 y 上多个占位的横向区间先合并再取反：
 * 相邻相接区间视为一段占用，不产出零宽缝；FULL_BLEED 占位记整行占用，该行无可用段。
 */
data class FlowPath(val pageWidth: Float) {

    /**
     * 求 y 行绕开 [boxes] 后的可用段列表，按 x 升序。
     *
     * @param y 行顶 y 坐标。
     * @param boxes 本行及跨行的已落版占位；未落版占位不入参。
     */
    fun segmentsOf(y: Float, boxes: List<FloatRect>): List<FlowSegment> {
        val occupied = boxes
            .filter { y >= it.y && y < it.bottom }
            .map { box ->
                // FULL_BLEED 整行独占：不论矩形宽窄，同行都不排文字。
                if (box.align == FloatAlign.FULL_BLEED) 0f to pageWidth else box.x to box.right
            }
            .sortedBy { it.first }

        val merged = mutableListOf<Pair<Float, Float>>()
        for ((left, right) in occupied) {
            val last = merged.lastOrNull()
            if (last == null || left > last.second) {
                merged.add(left to right)
            } else {
                merged[merged.size - 1] = last.first.coerceAtMost(left) to last.second.coerceAtLeast(right)
            }
        }

        val segments = mutableListOf<FlowSegment>()
        var cursor = 0f
        for ((left, right) in merged) {
            if (left > cursor) {
                segments.add(FlowSegment(y, cursor, left))
            }
            if (right > cursor) {
                cursor = right
            }
        }
        if (cursor < pageWidth) {
            segments.add(FlowSegment(y, cursor, pageWidth))
        }
        return segments
    }
}
