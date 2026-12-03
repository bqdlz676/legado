package io.legado.app.core.text.layout.figure

/**
 * 单图落位结果。
 *
 * @property pushed 整块（图+图注）在当前页放不下，整图下推到新页。
 * @property fitPage 图本身超整页高，降级缩到整页高。
 * @property groupPushed 图组在当前页放不下，整组下推到新页。
 * @property occupiedHeight 本块在页内占用的高（图 + 间距 + 注文）。
 */
data class PlacedFigure(
    val box: FigureBox,
    val caption: CaptionBlock?,
    val pushed: Boolean,
    val fitPage: Boolean,
    val groupPushed: Boolean,
    val occupiedHeight: Float,
)

/**
 * 整版分页计划：页序即阅读序，每页内图按入序排列；不跨页切图。
 */
data class FigurePlan(val pages: List<List<PlacedFigure>>) {

    /** 全部落位图（摊平页序），供统计与上层遍历。 */
    val all: List<PlacedFigure> get() = pages.flatten()
}

/**
 * 图版分页器：纯几何裁决，只决定图块落哪一页、打什么标记；不绘制、不折行、不编号。
 *
 * 〔三条硬口径〕
 * 1. 整图不切页：图加图注整块放不下，整块下推，不留半图在上一页。
 * 2. 图本身超整页高：降级缩到整页高并标 [PlacedFigure.fitPage]，不再二次下推。
 * 3. 图组（同 [FigureBox.groupId]）必须连续同页：放不下整组下推，标 [PlacedFigure.groupPushed]；
 *    组内不允许拆开分置两页——地图四联、器物组图拆开即失其对照关系。
 */
object FigurePager {

    /** 分页输入与落位之间的临时成员：原图框、图注、是否经超页降级。 */
    private data class Member(
        val box: FigureBox,
        val caption: CaptionBlock?,
        val fitPage: Boolean,
    )

    /**
     * 排布一序列图块。
     *
     * @param figures 图框序列（已过 [FigureBox.of] 缩放）；入序即阅读序，不改入参。
     * @param captions 图注按图 id 索引；缺条目视为无图注。
     * @param metrics 版心度量。
     */
    fun plan(
        figures: List<FigureBox>,
        captions: Map<String, CaptionBlock?>,
        metrics: FigureMetrics,
    ): FigurePlan {
        val groups = groupConsecutive(figures)
        val pages = mutableListOf<MutableList<PlacedFigure>>()
        var current = mutableListOf<PlacedFigure>()
        var remaining = metrics.contentHeight

        for (group in groups) {
            val members = group.map { box -> fitOversize(box, captions[box.id], metrics) }
            val heights = members.map { blockHeight(it, metrics) }
            val total = heights.sum()
            val isGroup = group.first().groupId != null

            if (total <= remaining) {
                members.forEachIndexed { idx, m ->
                    current += PlacedFigure(
                        box = m.box,
                        caption = m.caption,
                        pushed = false,
                        fitPage = m.fitPage,
                        groupPushed = false,
                        occupiedHeight = heights[idx],
                    )
                }
                remaining -= total
            } else {
                if (current.isNotEmpty()) {
                    pages += current
                    current = mutableListOf()
                    remaining = metrics.contentHeight
                }
                if (total <= metrics.contentHeight) {
                    // 整块/整组下推到新页：单图标 pushed，图组标 groupPushed。
                    members.forEachIndexed { idx, m ->
                        current += PlacedFigure(
                            box = m.box,
                            caption = m.caption,
                            pushed = !isGroup,
                            fitPage = m.fitPage,
                            groupPushed = isGroup,
                            occupiedHeight = heights[idx],
                        )
                    }
                    remaining -= total
                } else {
                    // 整组超整页高：逐图独占一页兜底，仍不拆图；超页单图已走 fitPage。
                    members.forEachIndexed { idx, m ->
                        pages += mutableListOf(
                            PlacedFigure(
                                box = m.box,
                                caption = m.caption,
                                pushed = false,
                                fitPage = m.fitPage,
                                groupPushed = isGroup,
                                occupiedHeight = heights[idx],
                            ),
                        )
                    }
                    current = mutableListOf()
                    remaining = metrics.contentHeight
                }
            }
        }
        if (current.isNotEmpty()) pages += current
        return FigurePlan(pages)
    }

    /** 把同号连续图归为一组；null 组号各成单图。相邻不同号不并组。 */
    private fun groupConsecutive(figures: List<FigureBox>): List<List<FigureBox>> {
        val out = mutableListOf<MutableList<FigureBox>>()
        for (figure in figures) {
            val last = out.lastOrNull()
            if (last != null && figure.groupId != null && last.first().groupId == figure.groupId) {
                last += figure
            } else {
                out += mutableListOf(figure)
            }
        }
        return out
    }

    /** 超整页高的图降级缩到整页高；未超则原样返回。 */
    private fun fitOversize(box: FigureBox, caption: CaptionBlock?, metrics: FigureMetrics): Member {
        if (box.height <= metrics.contentHeight) return Member(box, caption, false)
        val ratio = metrics.contentHeight / box.height
        val fitted = box.copy(
            width = box.width * ratio,
            height = metrics.contentHeight,
            scale = box.scale * ratio,
        )
        return Member(fitted, caption, true)
    }

    /** 单块占高：图高 + 图注间距 + 注文高；无图注不占间距。 */
    private fun blockHeight(member: Member, metrics: FigureMetrics): Float {
        val captionHeight = member.caption?.height ?: 0f
        val gap = if (member.caption != null) metrics.captionGap else 0f
        return member.box.height + gap + captionHeight
    }
}
