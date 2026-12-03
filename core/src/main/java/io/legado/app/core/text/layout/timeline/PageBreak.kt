package io.legado.app.core.text.layout.timeline

import kotlin.math.coerceAtLeast

/**
 * 落位行：归格后的一行在某页的排布结果。
 *
 * @property row 原行（已归格的年表行，一行即一年）。
 * @property moved 当前页放不下，整行下推到新页。
 * @property oversize 行高超过整页可排高，独占一页兜底。
 * @property occupiedHeight 本行在页内占用高（px）。
 */
data class PlacedRow(
    val row: TimelineRow,
    val moved: Boolean,
    val oversize: Boolean,
    val occupiedHeight: Float,
)

/** 分页计划：页序即阅读序；[all] 摊平页序供统计与上层遍历。 */
data class PageBreakPlan(val pages: List<List<PlacedRow>>) {
    val all: List<PlacedRow> get() = pages.flatten()
}

/**
 * 年表分页器：纯几何裁决，只决定行落哪一页、打什么标记；不绘制、不折行。
 *
 * 〔表头口径〕每页预留表头高 [headerHeightPx]，可排高 = 页高 − 表头高；表头由上层
 * 每页重复绘制，本层只在量里扣除。
 * 〔同年不拆〕一格一行，整格不切页：当前页放不下就整行挪下一页，标 [PlacedRow.moved]，
 * 不留半格在上一页——同一年事件拆开即失其同年对照。
 * 〔超页兜底〕单行高于整页可排高：不二次下推，独占一页标 [PlacedRow.oversize]；
 * 本层不缩行，上层应回算行高（降 maxLines 或折条目）。
 */
object PageBreak {

    /**
     * 把行序列裁成页区间。
     *
     * @param rows 已归格的行序列（一行一年）；入序即阅读序，不改入参。
     * @param pageHeightPx 整页高（px，含表头）。
     * @param headerHeightPx 每页表头预留高（px）。
     */
    fun breakPages(
        rows: List<TimelineRow>,
        pageHeightPx: Float,
        headerHeightPx: Float,
    ): PageBreakPlan {
        val contentHeight = (pageHeightPx - headerHeightPx).coerceAtLeast(0f)
        val pages = mutableListOf<MutableList<PlacedRow>>()
        var current = mutableListOf<PlacedRow>()
        var remaining = contentHeight

        for (row in rows) {
            if (row.heightPx > contentHeight) {
                // 超整页可排高：先收口当前页，再独占一页；不计 moved。
                if (current.isNotEmpty()) {
                    pages += current
                    current = mutableListOf()
                    remaining = contentHeight
                }
                pages += mutableListOf(
                    PlacedRow(row = row, moved = false, oversize = true, occupiedHeight = row.heightPx),
                )
                continue
            }
            if (row.heightPx <= remaining) {
                current += PlacedRow(
                    row = row,
                    moved = false,
                    oversize = false,
                    occupiedHeight = row.heightPx,
                )
                remaining -= row.heightPx
            } else {
                // 当前页余量不足：整行下推新页，标 moved；不在当前页留半行。
                if (current.isNotEmpty()) {
                    pages += current
                    current = mutableListOf()
                    remaining = contentHeight
                }
                current += PlacedRow(
                    row = row,
                    moved = true,
                    oversize = false,
                    occupiedHeight = row.heightPx,
                )
                remaining -= row.heightPx
            }
        }
        if (current.isNotEmpty()) pages += current
        return PageBreakPlan(pages)
    }
}
