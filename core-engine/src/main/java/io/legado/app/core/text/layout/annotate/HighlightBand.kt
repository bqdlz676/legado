package io.legado.app.core.text.layout.annotate

/**
 * 一条批注在一行内的高亮色带切块。
 *
 * @property rect 该行色带矩形；覆盖首字起点到末字终点，跨行按行切块。
 * @property color 批注颜色值对象。
 * @property bandIndex 同区间多色的绘制顺序：入参序即绘制序，后画者 index 大、盖在先画之上。
 * @property stacked 本切块是否与另一条批注的切块在同一行重叠。
 * @property stackDepth 重叠层数：自身一层 + 与之相交的其他切块数。
 * @property clamped 切块是否被版心边界钳回过。
 */
data class BandSlice(
    val rect: AnnotateRect,
    val color: AnnotateColor,
    val bandIndex: Int,
    val stacked: Boolean,
    val stackDepth: Int,
    val clamped: Boolean,
)

/**
 * 一条批注跨多行的高亮结果：每行一块，行序即阅读序。
 *
 * @property annotation 原始批注（半开区间、样式、颜色、noteId）。
 * @property slices 逐行切块；空批注或全空矩形时为空表。
 */
data class BandSpan(
    val annotation: Annotation,
    val slices: List<BandSlice>,
)

/**
 * 一条批注的待排高亮：批注本体 + 上层按行切好的字身矩形表。
 *
 * 〔为什么切块由上层给〕换行、断行、竖排走向归排版层；本层只做同区间多色的
 * 绘制顺序裁决与重叠标记，不重算行分界。
 */
data class AnnotateBand(
    val annotation: Annotation,
    val rects: List<AnnotateRect>,
)

/**
 * 高亮色带排布器：纯几何裁决，只给切块矩形、叠标标记与绘制顺序；不绘制、不改区间。
 *
 * 〔覆盖口径〕首行切块左沿取首字起点，末行切块右沿取末字终点；行内其余空隙归排版层。
 * 〔叠标口径〕同一区间被多条批注覆盖时，按入参先后定绘制序——先画在下、后画盖在上；
 * 相交切块双方都标 [BandSlice.stacked]，重叠层数按相交条数累加。
 */
object HighlightBand {

    /**
     * 排布本页全部高亮批注。
     *
     * @param bands 候选批注；入参序即绘制序，内部不改写入参顺序。
     * @param page 版心边界；为 null 不做越界钳制。
     * @return 与入参同序的 [BandSpan]；空批注产出空切片表。
     */
    fun layout(bands: List<AnnotateBand>, page: PageBounds? = null): List<BandSpan> {
        val spans = mutableListOf<BandSpan>()
        val allSlices = mutableListOf<BandSlice>()

        bands.forEachIndexed { index, band ->
            if (band.annotation.isEmpty) {
                spans += BandSpan(band.annotation, emptyList())
                return@forEachIndexed
            }
            val slices = band.rects.filterNot { it.isEmpty }.map { rect ->
                val clampedRect = clampRect(rect, page)
                BandSlice(
                    rect = clampedRect.rect,
                    color = band.annotation.color,
                    bandIndex = index,
                    stacked = false,
                    stackDepth = 1,
                    clamped = clampedRect.clamped,
                )
            }
            spans += BandSpan(band.annotation, slices)
            allSlices += slices
        }

        markOverlaps(allSlices)
        // 叠标结果回写到各 Span 的切片表：对外回执读到的就是带 stacked / 层数的切块。
        var cursor = 0
        return spans.map { span ->
            val updated = span.slices.map { allSlices[cursor++] }
            span.copy(slices = updated)
        }
    }

    /** 两两比对切块相交；相交双方记 stacked 并累加层数。同一条批注的行切块不互标。 */
    private fun markOverlaps(slices: MutableList<BandSlice>) {
        for (i in slices.indices) {
            var overlaps = 0
            for (j in slices.indices) {
                if (i == j || slices[i].bandIndex == slices[j].bandIndex) continue
                if (slices[i].rect.intersects(slices[j].rect)) overlaps += 1
            }
            if (overlaps > 0) {
                slices[i] = slices[i].copy(stacked = true, stackDepth = 1 + overlaps)
            }
        }
    }

    /** 矩形出页钳回版心；无边界时原样回传。 */
    private fun clampRect(rect: AnnotateRect, page: PageBounds?): ClampedRect {
        if (page == null) return ClampedRect(rect, false)
        val clamped = AnnotateRect(
            left = page.clampX(rect.left),
            top = page.clampY(rect.top),
            right = page.clampX(rect.right),
            bottom = page.clampY(rect.bottom),
        )
        val moved = clamped.left != rect.left || clamped.top != rect.top ||
            clamped.right != rect.right || clamped.bottom != rect.bottom
        return ClampedRect(clamped, moved)
    }

    private data class ClampedRect(val rect: AnnotateRect, val clamped: Boolean)
}
