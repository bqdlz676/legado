package io.legado.app.core.text.layout.vertical

/**
 * 竖排注音占位：把注音块挂到对应正文列的侧边，横向不得越过本列中线；越界先缩排再落位。
 *
 * 为什么归 core：注音可用宽、越界判定与缩比都是给定字宽后的几何决策；不碰字体绘制，注音
 * 小字的实际字形、基线与墨色归渲染接线层。
 *
 * 〔越界口径〕注音挂在正文列侧边，可用半宽为列宽的一半（列中线到列边）；注音半宽超出此值
 * 即判越界：先把宽度压到 [CLIP_RATIO] 倍再排，压后仍越界则不再继续压（低于可读性下限），
 * 保留压后宽度并以 clipped 留痕，交上层决定换行或转后缀。
 */
object RubyPlacement {

    /** 越界后缩排比例：压到此宽度再排一次，仍越界即停。 */
    const val CLIP_RATIO: Float = 0.6f

    /** 待排注音条目：锚点正文下标、注音文本、注音块全宽（格）。 */
    data class RubyMark(
        val charIndex: Int,
        val text: String,
        val width: Float,
    )

    /** 已落位注音：锚点下标、所在列、纵向挂点中线、最终宽度、是否发生过越界缩排。 */
    data class RubySlot(
        val charIndex: Int,
        val column: Int,
        val yCenter: Float,
        val width: Float,
        val clipped: Boolean,
    )

    /** 占位结果：落位序列与找不到锚点的注音下标（不静默丢条目）。 */
    data class RubyPlacementResult(
        val slots: List<RubySlot>,
        val orphanIndices: List<Int>,
    )

    /**
     * 占位入口：注音按锚点下标回查落点；锚点缺失进 [RubyPlacementResult.orphanIndices]，
     * 不抛异常。空注音列表直返空结果。
     */
    fun place(marks: List<RubyMark>, layout: VerticalLayout.VerticalLayoutResult): RubyPlacementResult {
        if (marks.isEmpty()) {
            return RubyPlacementResult(emptyList(), emptyList())
        }

        val columnWidth = layout.metrics.columnWidth
        val anchorByIndex = layout.chars.associateBy { it.point.charIndex }
        val slots = ArrayList<RubySlot>(marks.size)
        val orphans = ArrayList<Int>()

        for (mark in marks) {
            val anchor = anchorByIndex[mark.charIndex]
            if (anchor == null) {
                orphans += mark.charIndex
                continue
            }
            slots += placeOne(mark, anchor.point, columnWidth)
        }
        return RubyPlacementResult(slots, orphans)
    }

    /** 单条注音：先按原宽判越界，越界缩到 0.6 倍重判；clipped 只记录发生过缩排。 */
    private fun placeOne(mark: RubyMark, anchor: VerticalPoint, columnWidth: Float): RubySlot {
        val halfAvailable = columnWidth / 2f
        var width = mark.width
        var clipped = false

        if (width / 2f > halfAvailable) {
            clipped = true
            width = width * CLIP_RATIO
        }
        // 缩后仍越界：不再下压宽度，避免注音笔画粘连；压后宽即为最终落位宽。

        return RubySlot(
            charIndex = mark.charIndex,
            column = anchor.column,
            yCenter = anchor.yCenter,
            width = width,
            clipped = clipped,
        )
    }
}
