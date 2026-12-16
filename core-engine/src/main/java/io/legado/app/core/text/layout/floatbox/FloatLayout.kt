package io.legado.app.core.text.layout.floatbox

import kotlin.math.ceil

/**
 * 候选行：分页 / 断行层给出的可落版行锚点，序号与原文行序一致。
 */
data class CandidateLine(val ordinal: Int, val y: Float)

/**
 * 落版度量：纯注入，本层不读全局字号、行距与版心边距。
 */
data class LayoutMetrics(
    val pageWidth: Float,
    val pageHeight: Float,
    val lineHeight: Float,
)

/**
 * 绕排落版结果：落版与否、顺延标记、落位行、实际占位矩形、占整行数、命中段序号。
 *
 * @property placed 是否在候选行内找到可用位；false 表示整页无位，交上层换页处理。
 * @property deferred 找到的可用位晚于首个候选行（顺延落版）；未落版也置 true。
 * @property deferredFromOrdinal 原拟落版的首个候选行序号；无候选行记 null。
 * @property rowOrdinal 实际落版行序号；未落版记 null。
 * @property rect 实际占位矩形；未落版记 null。
 * @property consumedRows 图高折成的整行数（向上取整）。
 * @property segmentIndex 命中的可用段序号；未落版记 null。
 */
data class FloatResult(
    val placed: Boolean,
    val deferred: Boolean,
    val deferredFromOrdinal: Int?,
    val rowOrdinal: Int?,
    val rect: FloatRect?,
    val consumedRows: Int,
    val segmentIndex: Int?,
)

/**
 * 绕排落版器：纯几何裁决，只决定图落在哪一行哪一段；不做断行、不绘制。
 *
 * 〔落点口径〕LEFT 贴段首、RIGHT 贴段末、CENTER 落最宽段居中、FULL_BLEED 独占整行；
 * 当前行所有段都放不下即顺延到下一候选行，并在结果上留 deferred 痕；纵向越出
 * 版心高同样顺延，不在行底压字。
 */
object FloatLayout {

    /**
     * 图高折整行：向上取整。
     *
     * 为什么整行取整：半行高的占位会让相邻文字行的下半截贴到图沿，肉眼可见
     * 「字压图边」；按整行预留后，文字行要么整行在图侧、要么整行绕开，边界干净。
     */
    fun consumedRowsOf(height: Float, lineHeight: Float): Int {
        if (lineHeight <= 0f || height <= 0f) return 0
        return ceil(height / lineHeight).toInt().coerceAtLeast(0)
    }

    /**
     * 为图片占位选首个可行落点。
     *
     * @param box 待落版占位（对齐声明与宽高已定，坐标由本层按段重定）。
     * @param lines 候选行，按行序递增。
     * @param metrics 版心宽高与行高。
     * @param existing 同页已落版占位；落点段必须绕开它们。
     */
    fun place(
        box: FloatRect,
        lines: List<CandidateLine>,
        metrics: LayoutMetrics,
        existing: List<FloatRect> = emptyList(),
    ): FloatResult {
        val consumedRows = consumedRowsOf(box.h, metrics.lineHeight)
        val firstOrdinal = lines.firstOrNull()?.ordinal
        val path = FlowPath(metrics.pageWidth)

        for (line in lines) {
            val segments = path.segmentsOf(line.y, existing)
            val anchor = resolveAnchor(box, segments, metrics.pageWidth) ?: continue
            val bottom = line.y + consumedRows * metrics.lineHeight
            if (bottom > metrics.pageHeight) continue
            val placedRect = box.copy(x = anchor.x, y = line.y)
            return FloatResult(
                placed = true,
                deferred = line.ordinal != firstOrdinal,
                deferredFromOrdinal = firstOrdinal,
                rowOrdinal = line.ordinal,
                rect = placedRect,
                consumedRows = consumedRows,
                segmentIndex = anchor.segmentIndex,
            )
        }

        return FloatResult(
            placed = false,
            deferred = true,
            deferredFromOrdinal = firstOrdinal,
            rowOrdinal = null,
            rect = null,
            consumedRows = consumedRows,
            segmentIndex = null,
        )
    }

    /** 段内落点：x 为占位左沿；返回段序号供上层回查。 */
    private data class Anchor(val x: Float, val segmentIndex: Int)

    private fun resolveAnchor(
        box: FloatRect,
        segments: List<FlowSegment>,
        pageWidth: Float,
    ): Anchor? = when (box.align) {
        FloatAlign.LEFT -> {
            val idx = segments.indexOfFirst { it.width >= box.w }
            if (idx >= 0) Anchor(segments[idx].xStart, idx) else null
        }
        FloatAlign.RIGHT -> {
            val idx = segments.indexOfFirst { it.width >= box.w }
            if (idx >= 0) Anchor(segments[idx].xEnd - box.w, idx) else null
        }
        FloatAlign.CENTER -> {
            val best = segments.filter { it.width >= box.w }.maxByOrNull { it.width }
            val idx = if (best == null) -1 else segments.indexOf(best)
            if (idx >= 0) {
                val seg = segments[idx]
                Anchor(seg.xStart + (seg.width - box.w) / 2f, idx)
            } else {
                null
            }
        }
        FloatAlign.FULL_BLEED -> {
            // 独占行要求整行无文字段；有侧段即不接受并排。
            val idx = segments.indexOfFirst { it.width >= pageWidth - ANCHOR_EPSILON }
            if (idx >= 0) Anchor(0f, idx) else null
        }
    }

    /** 满宽判定容差：浮点累计误差内视为整行。 */
    private const val ANCHOR_EPSILON: Float = 1e-4f
}
