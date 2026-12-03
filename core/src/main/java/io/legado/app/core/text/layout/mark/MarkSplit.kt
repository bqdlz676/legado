package io.legado.app.core.text.layout.mark

/**
 * 排版取向：决定标记挂在字身哪一侧。横排线悬字下，竖排线列字右；几何口径见 [MarkPlacer]。
 */
enum class Orientation {

    /** 横排：阅读走向自左向右，标记沿水平方向延展、挂字身下方。 */
    HORIZONTAL,

    /** 竖排：阅读走向自上而下、列自右向左，标记沿纵向延展、挂字身右侧。 */
    VERTICAL,
}

/**
 * 已排版单个字身的轻量落点：字位序 + 几何 + 避让标记。
 *
 * 为什么本包自定义：排版各单并行互不引用，本包不读断行 / 分页 / 竖排兄弟件的字位类型；
 * 上层把已排好的行折算成本槽注入即可，换排版引擎不需要改动本内核。
 *
 * @property ordinal 正文字位序（从 0 起），区间回链与逐字对齐都取它。
 * @property x 字身左沿 x（格）。
 * @property y 字身上沿 y（格）。
 * @property width 字身宽（格）。
 * @property height 字身高（格）。
 * @property isPunct 标点位：专名线不落在标点上，避让层跳到下一个非标点字。
 * @property rubySmall 注音 / 小字位：标记整体上移半行避让注音层。
 * @property lineIndex 所在行号（页内顺序）。
 * @property pageIndex 所在页号；跨页切段靠它区分段归属。
 */
data class GlyphCell(
    val ordinal: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val isPunct: Boolean,
    val rubySmall: Boolean,
    val lineIndex: Int,
    val pageIndex: Int,
)

/**
 * 已排好的一行（竖排时即一列）：行号、页号、取向、行高与字身序列。
 *
 * 〔区间口径〕行覆盖半开字位区间 `[startOrdinal, endOrdinal)`；空行不参与切段相交。
 */
data class LineFrame(
    val lineIndex: Int,
    val pageIndex: Int,
    val orientation: Orientation,
    val lineHeight: Float,
    val cells: List<GlyphCell>,
) {

    /** 空行：无字身，切段与落位都跳过，不抛空指针。 */
    val isEmpty: Boolean get() = cells.isEmpty()

    /** 行首字位序（含）；空行记 0，仅作占位，不参与相交判定。 */
    val startOrdinal: Int get() = cells.firstOrNull()?.ordinal ?: 0

    /** 行尾之后的字位序（不含）；空行记 0。 */
    val endOrdinal: Int get() = cells.lastOrNull()?.let { it.ordinal + 1 } ?: 0

    /** 按字位序回查字身；缺失返回 null，由上层判空区间。 */
    fun cellAt(ordinal: Int): GlyphCell? = cells.firstOrNull { it.ordinal == ordinal }
}

/**
 * 区间切开后的一段：落在单行 / 单页内，携带前后是否还有续段的收笔标记。
 *
 * 〔continues 口径〕`continuesPrev` 为 true 表示区间前段仍在上一行 / 上一页，本线段不收首笔；
 * `continuesNext` 为 true 表示后段续到下一行 / 下一页，本线段不收尾笔。绘制层据此决定端点
 * 是否画收笔圆角；跨行与跨页共用同一口径，页号变化只换归属，不改对称关系。
 */
data class MarkSegment(
    val spanId: Int,
    val kind: MarkKind,
    val startOrdinal: Int,
    val endOrdinal: Int,
    val lineIndex: Int,
    val pageIndex: Int,
    val continuesPrev: Boolean,
    val continuesNext: Boolean,
) {

    /** 本段覆盖字数；空段记 0。 */
    val length: Int get() = (endOrdinal - startOrdinal).coerceAtLeast(0)
}

/**
 * 切段器：把一条专名区间按已排行 / 页切开；不做避让、不算几何，只判断点与续段标记。
 *
 * 为什么切段独立成层：避让要在单行内裁决冲突，落位要按行给几何；先把区间对齐到行 / 页
 * 边界，后两层才不用反复回查跨页归属。
 */
object MarkSplit {

    /**
     * 批量切段。
     *
     * 空区间直返不出段；帧按字位序排序后相交，不改入参顺序；一段只落在单行单页内。
     *
     * @param spans 待切区间；允许乱序、允许含空区间。
     * @param frames 已排行 / 页帧序列；cells 须按排版顺序排列。
     */
    fun split(spans: List<MarkSpan>, frames: List<LineFrame>): List<MarkSegment> {
        if (spans.isEmpty() || frames.isEmpty()) return emptyList()

        val orderedFrames = frames.sortedBy { it.startOrdinal }
        val segments = mutableListOf<MarkSegment>()

        for (span in spans) {
            if (span.isEmpty) continue
            segments += splitOne(span, orderedFrames)
        }
        return segments
    }

    /** 单条区间：逐帧求半开相交，断点处按是否还挂着区间首尾打 continues 标记。 */
    private fun splitOne(span: MarkSpan, frames: List<LineFrame>): List<MarkSegment> {
        val out = mutableListOf<MarkSegment>()
        for (frame in frames) {
            if (frame.isEmpty) continue
            val lo = maxOf(span.startOrdinal, frame.startOrdinal)
            val hi = minOf(span.endOrdinal, frame.endOrdinal)
            if (lo >= hi) continue

            out += MarkSegment(
                spanId = span.id,
                kind = span.kind,
                startOrdinal = lo,
                endOrdinal = hi,
                lineIndex = frame.lineIndex,
                pageIndex = frame.pageIndex,
                continuesPrev = lo > span.startOrdinal,
                continuesNext = hi < span.endOrdinal,
            )
        }
        return out
    }
}
