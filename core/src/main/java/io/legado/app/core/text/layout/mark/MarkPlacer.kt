package io.legado.app.core.text.layout.mark

/**
 * 一个字位上的最终落位：几何 + 种类 + 收笔 / 避让标记；绘制层按此画线有点，不再回查区间。
 *
 * @property spanId 所属区间编号，回链原文用。
 * @property kind 标记种类；落位不改种类，多 kinds 并存互不串色。
 * @property ordinal 落位字位序。
 * @property x 标记附着边起点 x（格）：横排为左沿，竖排为右沿外距点。
 * @property y 标记附着边起点 y（格）：横排为下沿下距点，竖排为上沿。
 * @property length 标记延展长度（格）：横排取字宽，竖排取字高。
 * @property lineIndex 所在行号。
 * @property pageIndex 所在页号。
 * @property continuesPrev 前段仍在上一行 / 页，不收首笔。
 * @property continuesNext 后段续到下一行 / 页，不收尾笔。
 * @property rubyShifted 注音 / 小字行上移半行后的落位。
 * @property overlapped 本落位是重叠顺延目标位（非原冲突位）。
 */
data class Placement(
    val spanId: Int,
    val kind: MarkKind,
    val ordinal: Int,
    val x: Float,
    val y: Float,
    val length: Float,
    val lineIndex: Int,
    val pageIndex: Int,
    val continuesPrev: Boolean,
    val continuesNext: Boolean,
    val rubyShifted: Boolean,
    val overlapped: Boolean,
)

/**
 * 落位器：把避让保留位逐字映射成几何；只算坐标与长度，不绘制、不改裁决。
 *
 * 〔为什么随取向镜像〕横排阅读走向自左向右，专名线沿水平延展、悬在字身下方；竖排阅读走向
 * 自上而下、列自右向左，线沿纵向延展、列在字身右侧（阅读侧外侧）。附着边必须贴合延展方向：
 * 横排挂下沿、竖排挂右沿；若竖排仍照搬横排挂字下，横线会横在列底压住下行注音，故取向翻转时
 * 几何轴与附着边一起镜像。
 *
 * 〔半行偏移口径〕注音 / 小字行的标记整体上移半行：横排 y 向上提半行高，竖排同样沿纵向提
 * 半行高（竖排注音挂在字右旁，纵向让位与横排一致）；半行比例集中在 [RUBY_SHIFT_RATIO]。
 */
object MarkPlacer {

    /** 注音行避让上移比例：半行。规格未另给值，按半行兜底，避免压住注音小字。 */
    const val RUBY_SHIFT_RATIO: Float = 0.5f

    /**
     * 批量落位。
     *
     * @param report 避让裁决；只消费其保留位。
     * @param segments 切段序列，供回查行 / 页归属与 continues 收笔标记。
     * @param frames 已排行 / 页帧，供字位几何回查。
     * @param spans 原始区间，供按 spanId 回查注入样式偏移。
     */
    fun place(
        report: AvoidReport,
        segments: List<MarkSegment>,
        frames: List<LineFrame>,
        spans: List<MarkSpan>,
    ): List<Placement> {
        if (report.kept.isEmpty() || frames.isEmpty()) return emptyList()

        val cellByOrdinal = frames.flatMap { it.cells }.associateBy { it.ordinal }
        val frameByOrdinal = frames.flatMap { f -> f.cells.map { it.ordinal to f } }.toMap()
        val segmentBySpan = segments.groupBy { it.spanId }
        val styleBySpan = spans.associateBy { it.id }

        return report.kept.mapNotNull { kept ->
            val cell = cellByOrdinal[kept.ordinal] ?: return@mapNotNull null
            val frame = frameByOrdinal[kept.ordinal] ?: return@mapNotNull null
            val segment = segmentBySpan[kept.spanId]
                ?.firstOrNull { kept.ordinal in it.startOrdinal until it.endOrdinal }
            val offset = styleBySpan[kept.spanId]?.style?.offset ?: MarkSpan.defaultStyle.offset

            val (x, y, length) = when (frame.orientation) {
                Orientation.HORIZONTAL -> {
                    val baseY = cell.y + cell.height + offset
                    val shiftedY = if (kept.rubyShifted) baseY - frame.lineHeight * RUBY_SHIFT_RATIO else baseY
                    Triple(cell.x, shiftedY, cell.width)
                }
                Orientation.VERTICAL -> {
                    val baseX = cell.x + cell.width + offset
                    val shiftedY = if (kept.rubyShifted) cell.y - frame.lineHeight * RUBY_SHIFT_RATIO else cell.y
                    Triple(baseX, shiftedY, cell.height)
                }
            }

            Placement(
                spanId = kept.spanId,
                kind = kept.kind,
                ordinal = kept.ordinal,
                x = x,
                y = y,
                length = length,
                lineIndex = frame.lineIndex,
                pageIndex = frame.pageIndex,
                continuesPrev = segment?.continuesPrev ?: false,
                continuesNext = segment?.continuesNext ?: false,
                rubyShifted = kept.rubyShifted,
                overlapped = kept.relief,
            )
        }
    }
}
