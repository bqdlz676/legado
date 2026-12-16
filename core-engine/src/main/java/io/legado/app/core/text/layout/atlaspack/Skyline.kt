package io.legado.app.core.text.layout.atlaspack

/**
 * 一个落位：字形在某页内的矩形（含留边，半开区间 [x, x+w) × [y, y+h)）。
 */
data class Placement(
    val box: GlyphBox,
    val page: Int,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
)

/**
 * 装箱回执：已落位字形、有效页数、超限标志与三类未落位清单。
 *
 * @property placements 已落位矩形，页号 0 起。
 * @property pages 有效页数（本层不产空白页）。
 * @property invalid 本体尺寸 ≤0 被跳过的字形。
 * @property oversize 超页尺寸、不进图集的字形。
 * @property overflow 达 [maxPages] 仍有字形未落位。
 * @property unplaced 达页数上限仍未落位的字形，完整保留、数量可统计，不丢。
 * @property invalidPage 页宽或页高 ≤0：整批返空。
 */
data class PackResult(
    val placements: List<Placement>,
    val pages: Int,
    val invalid: List<GlyphBox>,
    val oversize: List<GlyphBox>,
    val overflow: Boolean,
    val unplaced: List<GlyphBox>,
    val invalidPage: Boolean,
)

/** 页内一行：顶沿、行高与已用宽。行高由首字定，后入字形不得高于本行。 */
private class SkyRow(val top: Int, val height: Int) {
    var usedW: Int = 0
}

/** 一页 skyline 状态：行清单与已用高度。 */
private class SkyPage {
    val rows: MutableList<SkyRow> = mutableListOf()
    var bottom: Int = 0
}

/**
 * skyline 启发式装箱：每放一个字形先找当前最低可放行；同行放不下下沉新行；
 * 整页放不下开新页；页数达上限仍有未放字形标 [PackResult.overflow]，已放部分
 * 完整保留，未放数量可统计。
 */
object Skyline {

    /**
     * @param sorted 已按 [Order] 排好的字形；本层不二次排序。
     * @param pageW 页宽 px；≤0 判 [PackResult.invalidPage] 返空。
     * @param pageH 页高 px；≤0 同上。
     * @param maxPages 页数上限；<1 时全部落 [PackResult.unplaced] 并标 overflow。
     */
    fun pack(
        sorted: List<GlyphBox>,
        pageW: Int,
        pageH: Int,
        maxPages: Int,
    ): PackResult {
        if (pageW <= 0 || pageH <= 0) {
            return PackResult(
                placements = emptyList(),
                pages = 0,
                invalid = emptyList(),
                oversize = emptyList(),
                overflow = false,
                unplaced = emptyList(),
                invalidPage = true,
            )
        }

        val invalid = mutableListOf<GlyphBox>()
        val oversize = mutableListOf<GlyphBox>()
        val candidates = mutableListOf<GlyphBox>()
        for (box in sorted) {
            when {
                box.invalid -> invalid += box
                box.oversize(pageW, pageH) -> oversize += box
                else -> candidates += box
            }
        }

        val placements = mutableListOf<Placement>()
        val unplaced = mutableListOf<GlyphBox>()
        val pages = mutableListOf<SkyPage>()
        var overflow = false

        for (box in candidates) {
            val pw = box.paddedW
            val ph = box.paddedH
            var placed = false

            // 第一趟：已有行里找最低可放行——行高够、行尾宽够，行底最低者优先。
            var bestRow: SkyRow? = null
            var bestPage = -1
            for (pageIdx in pages.indices) {
                val fit = pages[pageIdx].rows
                    .filter { it.height >= ph && it.usedW + pw <= pageW }
                    .minByOrNull { it.top + it.height }
                if (fit != null && (bestRow == null ||
                    fit.top + fit.height < bestRow!!.top + bestRow!!.height)
                ) {
                    bestRow = fit
                    bestPage = pageIdx
                }
            }
            if (bestRow != null) {
                val row = bestRow!!
                placements += Placement(
                    box = box,
                    page = bestPage,
                    x = row.usedW,
                    y = row.top,
                    w = pw,
                    h = ph,
                )
                row.usedW += pw
                placed = true
            }

            // 第二趟：已有页内下沉新行；选已用高度最低的页落新行。
            if (!placed) {
                val openPage = pages.indices
                    .filter { pages[it].bottom + ph <= pageH }
                    .minByOrNull { pages[it].bottom }
                if (openPage != null) {
                    val page = pages[openPage]
                    val row = SkyRow(top = page.bottom, height = ph)
                    page.rows += row
                    row.usedW = pw
                    page.bottom += ph
                    placements += Placement(
                        box = box,
                        page = openPage,
                        x = 0,
                        y = row.top,
                        w = pw,
                        h = ph,
                    )
                    placed = true
                }
            }

            // 第三趟：整页放不下，开新页；页数达上限则留未放、标 overflow。
            if (!placed && pages.size < maxPages) {
                val page = SkyPage()
                val row = SkyRow(top = 0, height = ph)
                page.rows += row
                row.usedW = pw
                page.bottom = ph
                placements += Placement(
                    box = box,
                    page = pages.size,
                    x = 0,
                    y = 0,
                    w = pw,
                    h = ph,
                )
                pages += page
                placed = true
            }

            if (!placed) {
                unplaced += box
                overflow = true
            }
        }

        return PackResult(
            placements = placements.toList(),
            pages = pages.size,
            invalid = invalid.toList(),
            oversize = oversize.toList(),
            overflow = overflow,
            unplaced = unplaced.toList(),
            invalidPage = false,
        )
    }
}
