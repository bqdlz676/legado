package io.legado.app.core.text.layout.atlaspack

/**
 * 图集装箱统计快照：字形数、页数、六类标志次数、平均占用率、最碎片页号、
 * 首页字形数。占用率一律 0..1 小数，不给百分比符号；快照与内部计数脱钩，
 * 后续累加不改已出快照。
 */
data class AtlasStatsSnapshot(
    val glyphCount: Int,
    val pageCount: Int,
    val invalid: Int,
    val clamped: Int,
    val oversize: Int,
    val overflow: Int,
    val fragmented: Int,
    val blank: Int,
    val avgOccupancy: Double,
    val worstFragmentPage: Int?,
    val firstPageGlyphs: Int,
)

/**
 * 计数器：逐批喂入字形盒、装箱回执与碎片回执，出与输入逐项对账的快照。
 * 本件不做装箱判定，只累加各件已落定的标志。
 */
class AtlasStats {

    private var glyphCount = 0
    private var invalid = 0
    private var clamped = 0
    private var oversize = 0

    private var pageCount = 0
    private var firstPageGlyphs = 0
    private var overflow = 0

    private var fragmented = 0
    private var blank = 0
    private var occupancySum = 0.0
    private var occupancyPages = 0
    private var worstPage: Int? = null
    private var worstOccupancy = 1.0

    /** 记录一个输入字形；invalid 盒不再重复判 oversize。 */
    fun recordGlyph(box: GlyphBox, pageW: Int, pageH: Int) {
        glyphCount += 1
        if (box.invalid) invalid += 1
        if (box.clamped) clamped += 1
        if (!box.invalid && box.oversize(pageW, pageH)) oversize += 1
    }

    /** 记录装箱回执：页数、首页字形数与达上限未落位数量。 */
    fun recordPack(pack: PackResult) {
        pageCount = pack.pages
        firstPageGlyphs = pack.placements.count { it.page == 0 }
        overflow += pack.unplaced.size
    }

    /** 记录碎片回执：blank / fragmented 次数、占用率累加与最碎片页号。 */
    fun recordFrag(frag: FragResult) {
        blank += frag.blank
        fragmented += frag.fragmented
        for (page in frag.pages) {
            occupancySum += page.occupancy
            occupancyPages += 1
            if (page.fragmented && page.occupancy < worstOccupancy) {
                worstOccupancy = page.occupancy
                worstPage = page.page
            }
        }
    }

    /** 取当前统计快照；返回值与内部计数脱钩。 */
    fun snapshot(): AtlasStatsSnapshot = AtlasStatsSnapshot(
        glyphCount = glyphCount,
        pageCount = pageCount,
        invalid = invalid,
        clamped = clamped,
        oversize = oversize,
        overflow = overflow,
        fragmented = fragmented,
        blank = blank,
        avgOccupancy = if (occupancyPages == 0) 0.0 else occupancySum / occupancyPages,
        worstFragmentPage = worstPage,
        firstPageGlyphs = firstPageGlyphs,
    )

    companion object {

        /** 空集快照：无字形、无页、占用率 0、最碎片页号 null。 */
        val EMPTY: AtlasStatsSnapshot = AtlasStatsSnapshot(
            glyphCount = 0,
            pageCount = 0,
            invalid = 0,
            clamped = 0,
            oversize = 0,
            overflow = 0,
            fragmented = 0,
            blank = 0,
            avgOccupancy = 0.0,
            worstFragmentPage = null,
            firstPageGlyphs = 0,
        )
    }
}
