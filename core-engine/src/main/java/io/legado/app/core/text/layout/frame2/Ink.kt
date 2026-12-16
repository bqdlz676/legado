package io.legado.app.core.text.layout.frame2

/**
 * 上墨后的一面：线宽已乘墨阶，过细的面托底到 1px。
 *
 * @param invisible 乘完墨阶低于 0.5px、已托底 1px 的留痕；框线看不见等于没框。
 */
data class InkedBorder(
    val side: BorderSide,
    val thicknessPx: Double,
    val insetPx: Double,
    val doubleLine: Boolean,
    val invisible: Boolean,
)

/**
 * 上墨结果。
 *
 * @param invalid 墨阶 ≤0 或面数为 0 的脏输入留痕；墨阶脏值归 0.5，空面返空。
 * @param invisibleCount 过细托底的面数。
 * @param dominantCount 墨阶超可注入上限时的面数；框比字抢眼。
 * @param dominant 墨阶高于上限的总标。
 */
data class InkResult(
    val borders: List<InkedBorder>,
    val invalid: Boolean,
    val invisibleCount: Int,
    val dominantCount: Int,
    val dominant: Boolean,
)

/**
 * 线墨阶折算器：墨阶乘到每面线宽上，过细托底、过浓留痕，不接平台色值。
 */
object Ink {

    /** 墨阶脏值回落档：半墨，不淡不浓。 */
    const val DEFAULT_LEVEL: Double = 0.5

    /** 框线墨阶可注入上限：再高框比字抢眼。 */
    const val DOMINANT_CAP: Double = 0.9

    /** 可见下限 px：低于此值屏上断线，托底到 1px。 */
    const val INVISIBLE_FLOOR: Double = 0.5

    /** 托底线宽 px：多数屏上不断线的最低整数线宽。 */
    const val MIN_VISIBLE_PX: Double = 1.0

    /**
     * 把墨阶折到各面线宽上。
     *
     * @param borders 输入单面清单；脏方位面不参与折算。
     * @param inkLevel 墨阶 0..1；≤0 判 invalid 归 0.5。
     */
    fun ink(borders: List<Border>, inkLevel: Double): InkResult {
        if (borders.isEmpty()) {
            return InkResult(
                borders = emptyList(),
                invalid = true,
                invisibleCount = 0,
                dominantCount = 0,
                dominant = false,
            )
        }

        val levelInvalid = inkLevel <= 0.0
        val level = if (levelInvalid) DEFAULT_LEVEL else inkLevel
        val dominant = level > DOMINANT_CAP

        var invisibleCount = 0
        val out = borders.filter { !it.invalid }.map { border ->
            val rawWidth = border.effectiveThicknessPx * level
            val invisible = rawWidth < INVISIBLE_FLOOR
            if (invisible) invisibleCount += 1
            InkedBorder(
                side = border.side,
                thicknessPx = if (invisible) MIN_VISIBLE_PX else rawWidth,
                insetPx = border.effectiveInsetPx,
                doubleLine = border.doubleLine,
                invisible = invisible,
            )
        }

        return InkResult(
            borders = out,
            invalid = levelInvalid,
            invisibleCount = invisibleCount,
            dominantCount = if (dominant) out.size else 0,
            dominant = dominant,
        )
    }
}
