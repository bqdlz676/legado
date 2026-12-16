package io.legado.app.core.text.layout.fold

/** 折区种类：折起区（掀起的那片）/ 未翻区（仍贴在版面上的部分）。 */
enum class FoldRegionKind { FOLDED, UNFOLDED }

/**
 * 页内矩形折区：左 / 上 / 右 / 下沿，半开区间口径（含左、上沿，不含右、下沿）。
 *
 * 〔退化口径〕宽或高 ≤0 标 [collapsed]；调用方应剔除，对象仍保留数值供统计对账，
 * 不在切分函数里悄悄改值。
 */
data class FoldRegion(
    val kind: FoldRegionKind,
    val leftX: Double,
    val topY: Double,
    val rightX: Double,
    val bottomY: Double,
) {
    val width: Double = (rightX - leftX).coerceAtLeast(0.0)
    val height: Double = (bottomY - topY).coerceAtLeast(0.0)
    val area: Double = width * height
    val collapsed: Boolean = width <= 0.0 || height <= 0.0
}

/**
 * 折区切分：把页沿折边切成折起 / 未翻两矩形；斜折面以其包围矩形近似。
 *
 * 〔分区口径〕折边 foldX 与书脊之间为折起区，另一侧补满页宽为未翻区；两区在折边处
 * 贴合、半开区间不重叠，垂直切分口径下面积和等于页面积。退化条带标 collapsed 并
 * 从结果中剔除，不占可见区名额。
 */
object FoldRegions {

    /** 按折线切分页面；折线无效时返回空列表，不产出半张几何。 */
    fun regions(foldLine: FoldLine): List<FoldRegion> {
        if (foldLine.invalid) return emptyList()
        val w = foldLine.pageW
        val h = foldLine.pageH
        val sx = foldLine.spineX
        val fx = foldLine.foldX

        val folded = when {
            fx > sx -> FoldRegion(FoldRegionKind.FOLDED, sx, 0.0, fx, h)
            fx < sx -> FoldRegion(FoldRegionKind.FOLDED, fx, 0.0, sx, h)
            else -> FoldRegion(FoldRegionKind.FOLDED, sx, 0.0, sx, h)
        }
        val unfolded = when {
            fx > sx -> FoldRegion(FoldRegionKind.UNFOLDED, fx, 0.0, w, h)
            fx < sx -> FoldRegion(FoldRegionKind.UNFOLDED, 0.0, 0.0, fx, h)
            // 折边贴书脊：尚未翻开，整页归未翻区，避免补出两条零宽退化带。
            else -> FoldRegion(FoldRegionKind.UNFOLDED, 0.0, 0.0, w, h)
        }
        return listOf(folded, unfolded).filterNot { it.collapsed }
    }
}
