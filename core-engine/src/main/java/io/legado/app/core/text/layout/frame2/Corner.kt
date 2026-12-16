package io.legado.app.core.text.layout.frame2

import kotlin.math.max
import kotlin.math.min

/** 四角方位：顺时针环绕版框。 */
enum class CornerKind { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/**
 * 单个角的对齐结果。
 *
 * @param thicknessPx 角对齐线宽：相邻两面取较大者，角上不许出现台阶。
 * @param insetPx 角对齐内缩：相邻两面取较小者，内缩取小，免得出现内凹角。
 * @param mismatch 两面线宽不同、已取大者对齐的留痕。
 * @param insetDiff 两面内缩不同、已取小者对齐的留痕。
 * @param noCorner 相邻两面皆无、不出角的留痕。
 */
data class CornerResult(
    val thicknessPx: Double,
    val insetPx: Double,
    val mismatch: Boolean,
    val insetDiff: Boolean,
    val noCorner: Boolean,
)

/**
 * 四角对齐器：把相邻两面的线宽与内缩在角上收成同一档，只算几何，不画线。
 */
object Corner {

    /** 每个角相邻的两面。 */
    private val PAIRS: Map<CornerKind, Pair<BorderSide, BorderSide>> = mapOf(
        CornerKind.TOP_LEFT to (BorderSide.TOP to BorderSide.LEFT),
        CornerKind.TOP_RIGHT to (BorderSide.TOP to BorderSide.RIGHT),
        CornerKind.BOTTOM_LEFT to (BorderSide.BOTTOM to BorderSide.LEFT),
        CornerKind.BOTTOM_RIGHT to (BorderSide.BOTTOM to BorderSide.RIGHT),
    )

    /**
     * 按输入面清单出四角对齐结果；脏方位面不参与角接。
     *
     * @return 四角各一组线宽与内缩，次序见 [CornerKind]。
     */
    fun corner(borders: List<Border>): Map<CornerKind, CornerResult> {
        val bySide = borders.filter { !it.invalid }.associateBy { it.side }
        return PAIRS.mapValues { (_, pair) ->
            val first = bySide[pair.first]
            val second = bySide[pair.second]
            resolve(first, second)
        }
    }

    private fun resolve(a: Border?, b: Border?): CornerResult {
        if (a == null && b == null) {
            return CornerResult(thicknessPx = 0.0, insetPx = 0.0, mismatch = false, insetDiff = false, noCorner = true)
        }
        val first = a ?: b!!
        val second = b ?: a!!
        val bothPresent = a != null && b != null
        val thicknessA = first.effectiveThicknessPx
        val thicknessB = second.effectiveThicknessPx
        val insetA = first.effectiveInsetPx
        val insetB = second.effectiveInsetPx
        val mismatch = bothPresent && thicknessA != thicknessB
        val insetDiff = bothPresent && insetA != insetB
        return CornerResult(
            thicknessPx = max(thicknessA, thicknessB),
            insetPx = min(insetA, insetB),
            mismatch = mismatch,
            insetDiff = insetDiff,
            noCorner = false,
        )
    }
}
