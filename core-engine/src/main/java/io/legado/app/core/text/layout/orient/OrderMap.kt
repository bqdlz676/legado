package io.legado.app.core.text.layout.orient

/**
 * 阅读顺序表：行（横排）/ 列（竖排）字数表 → 扁平阅读序号。
 *
 * 〔序号口径〕阅读序号与模式无关：同一篇文字摊平后第 n 个字在两种模式下是同一个 n。
 * 横排行号自上而下、竖排列号自右向左，而 [lineIndex] 在两种模式下都已按阅读方向编号，
 * 故序号一律按「先 lineIndex、后 charIndex」的前缀和计算；模式只改几何落点，不改序号。
 *
 * 表在构造时压成前缀起点，传入即视为只读——后续字数变化由调用方重建新表，禁止原地改
 * 字数，否则同一序号会对应两套行列坐标。空表总字数为 0，定位一律返 null。
 */
class OrderMap(val lineLengths: List<Int>) {

    /** 每行（列）首字阅读序号：[prefix[l]] 即第 l 行首字序号。 */
    private val prefix: List<Int>

    /** 全书总字数；空表为 0。 */
    val totalChars: Int

    init {
        val p = ArrayList<Int>(lineLengths.size)
        var acc = 0
        for (len in lineLengths) {
            p += acc
            acc += len.coerceAtLeast(0)
        }
        prefix = p
        totalChars = acc
    }

    /** 行（列）字数；越界返 null。 */
    fun lineLength(lineIndex: Int): Int? =
        if (lineIndex in lineLengths.indices) lineLengths[lineIndex].coerceAtLeast(0) else null

    /**
     * 行列坐标 → 阅读序号；序号越界（行号不存在、行内序号超出该行字数）返 null，不就近补。
     * [mode] 保留给后续按模式分列次序的扩展；当前两种模式序号口径一致，序号不由模式改算。
     */
    fun readingRank(coord: GlyphCoord, mode: WritingMode): Int? {
        val len = lineLength(coord.lineIndex) ?: return null
        if (coord.charIndex < 0 || coord.charIndex >= len) return null
        return prefix[coord.lineIndex] + coord.charIndex
    }

    /**
     * 阅读序号 → 行列坐标；n 越界返 null。返回坐标的 x/y 为 0，页面落点由 [GlyphCoord.toPage]
     * 按模式回填；与 [readingRank] 互逆（合法序号往返不漂移）。
     */
    fun coordOfRank(rank: Int, mode: WritingMode): GlyphCoord? {
        if (totalChars == 0 || rank < 0 || rank >= totalChars) return null
        for (l in lineLengths.indices) {
            val len = lineLengths[l].coerceAtLeast(0)
            if (rank < prefix[l] + len) return GlyphCoord(l, rank - prefix[l])
        }
        return null
    }

    /**
     * 阅读顺序比较器：先比阅读序号，序号小者在前；同序号再按行列序号兜底，保证全序。
     * 竖排列序右先于左，已由列号编号方向承载，比较器不另行反序。
     */
    fun comparator(mode: WritingMode): Comparator<GlyphCoord> = compareBy(
        { readingRank(it, mode) ?: -1 },
        { it.lineIndex },
        { it.charIndex },
    )
}
