package io.legado.app.core.text.layout.atlaspack

/**
 * 单页碎片度量：占用率、最大连续空带宽与碎片标志。
 *
 * @property page 页号（0 起；blank 页不进 [FragResult.pages]）。
 * @property occupancy 占用率 0..1 小数，不给百分比符号。
 * @property freeBandW 最大连续空带宽宽 px。
 * @property freeBandH 最大连续空带宽高 px。
 * @property fragmented 最大空带宽宽或高不足最小可用块，且仍有未放字形。
 */
data class PageFrag(
    val page: Int,
    val occupancy: Double,
    val freeBandW: Int,
    val freeBandH: Int,
    val fragmented: Boolean,
)

/**
 * 碎片回执：剔空后的页度量、blank / fragmented 次数与最小可用块口径。
 */
data class FragResult(
    val pages: List<PageFrag>,
    val blank: Int,
    val fragmented: Int,
    val minBlock: Int,
)

/**
 * 碎片分析：逐页算占用率与最大连续空带宽；占用为 0 的页标 blank 并剔除，
 * 不留空页占页号；最大空带宽宽或高不足最小可用块、且仍有未放字形时标 fragmented。
 */
object Frag {

    /** 默认最小可用块：宽或高不足 4px 的空带谁都塞不进。 */
    const val DEFAULT_MIN_BLOCK = 4

    /**
     * @param placements 装箱回执里的已落位矩形。
     * @param pageW 页宽 px；≤0 返空度量。
     * @param pageH 页高 px；≤0 同上。
     * @param pageCount 装箱回执的有效页数；用于检出未落任何字形的空页。
     * @param pending 仍未放字形数；>0 才允许判 fragmented。
     * @param minBlock 最小可用块 px，默认 [DEFAULT_MIN_BLOCK]。
     */
    fun frag(
        placements: List<Placement>,
        pageW: Int,
        pageH: Int,
        pageCount: Int,
        pending: Int = 0,
        minBlock: Int = DEFAULT_MIN_BLOCK,
    ): FragResult {
        if (pageW <= 0 || pageH <= 0) {
            return FragResult(emptyList(), blank = 0, fragmented = 0, minBlock = minBlock)
        }

        val byPage = placements.groupBy { it.page }
        val lastPage = (pageCount - 1).coerceAtLeast(
            placements.maxOfOrNull { it.page } ?: -1,
        )
        val pages = mutableListOf<PageFrag>()
        var blank = 0
        var fragmented = 0

        for (page in 0..lastPage) {
            val items = byPage[page].orEmpty()
            val area = items.sumOf { it.w * it.h }
            if (items.isEmpty() || area <= 0) {
                blank += 1
                continue
            }

            val occupancy = (area.toDouble() / (pageW * pageH)).coerceIn(0.0, 1.0)
            val band = largestFreeBand(items, pageW, pageH)
            val split = pending > 0 && (band.first < minBlock || band.second < minBlock)
            if (split) fragmented += 1
            pages += PageFrag(
                page = page,
                occupancy = occupancy,
                freeBandW = band.first,
                freeBandH = band.second,
                fragmented = split,
            )
        }

        return FragResult(
            pages = pages,
            blank = blank,
            fragmented = fragmented,
            minBlock = minBlock,
        )
    }

    /**
     * 最大连续空带宽：行尾余缝（行宽 × 行高）与页底残余条（整宽 × 残余高）
     * 取面积最大者；非正尺寸的缝不计入。返回 (宽, 高)。
     */
    private fun largestFreeBand(
        items: List<Placement>,
        pageW: Int,
        pageH: Int,
    ): Pair<Int, Int> {
        var bestW = 0
        var bestH = 0
        var bestArea = 0

        val rows = items.groupBy { it.y }
        for (row in rows.values) {
            val usedW = row.maxOf { it.x + it.w }
            val rowH = row.maxOf { it.h }
            // 行尾余缝：整行高、行尾宽。
            val gapW = pageW - usedW
            if (gapW > 0 && rowH > 0) {
                val area = gapW * rowH
                if (area > bestArea) {
                    bestArea = area
                    bestW = gapW
                    bestH = rowH
                }
            }
            // 行内矮字下方侧条：矮字宽 × 行高与字高之差。
            for (item in row) {
                val stripH = rowH - item.h
                if (item.w > 0 && stripH > 0) {
                    val area = item.w * stripH
                    if (area > bestArea) {
                        bestArea = area
                        bestW = item.w
                        bestH = stripH
                    }
                }
            }
        }

        val bottom = items.maxOf { it.y + it.h }
        val residualH = pageH - bottom
        if (pageW > 0 && residualH > 0) {
            val area = pageW * residualH
            if (area > bestArea) {
                bestArea = area
                bestW = pageW
                bestH = residualH
            }
        }

        return bestW to bestH
    }
}
