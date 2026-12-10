package io.legado.app.core.host.eaveform

import kotlin.math.pow

/**
 * 檐·举折断面主机：由开间、柱高、材等推算额枋断面、出檐与举折曲线采样点。
 *
 * 纯 JVM、纯计算；nowMs 由调用方注入，主机不持有可变时钟。
 * 校验口径：非法入参返回 Failed 并附首个违规入参下标，绝不抛异常、绝不返回 null。
 */
class EaveFormHost {

    private companion object {
        /** 材等下限：一等材。 */
        const val GRADE_MIN = 1

        /** 材等上限：八等材。 */
        const val GRADE_MAX = 8

        /** 开间小于此值（米）视为极窄，两柱相迫，额枋断面需另核。 */
        const val NARROW_BAY = 1.5

        /** 开间大于此值（米）视为极跨，单跨额枋受力偏大，需提示加檩或加大断面。 */
        const val WIDE_BAY = 9.0

        /** 柱高小于此值（米）视为偏矮，举折曲线起举空间不足。 */
        const val SHORT_COLUMN = 1.8

        /** 举折曲线采样点数：点数够画出折坡，又不造成无谓渲染负担。 */
        const val CURVE_SAMPLES = 7

        /** 额枋广厚比：广取厚的二倍，适用厅堂额枋推定。 */
        const val BEAM_WIDTH_RATIO = 2.0

        /** 出檐率：自柱心出挑约为柱高的 0.45，落在宋制出檐三分至五分之间。 */
        const val OVERHANG_RATIO = 0.45

        /** 各材等对应的材厚（寸），依法式八等材厚递减；下标 0 对应一等材。 */
        val GRADE_DEPTH = doubleArrayOf(6.0, 5.5, 5.0, 4.8, 4.4, 4.0, 3.5, 3.0)
    }

    /**
     * 由开间、柱高、材等推算断面与举折。
     *
     * @param bayWidth 开间（米）；NaN 或非正记失败。
     * @param columnHeight 柱高（米）；NaN 或非正记失败。
     * @param grade 材等 1..8；越界记失败。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun compute(
        bayWidth: Double,
        columnHeight: Double,
        grade: Int,
        nowMs: Long,
    ): EaveState {
        // 先拦开间：NaN 与无穷大会污染后续比例与曲线计算，故在任何除法之前拒收。
        if (!bayWidth.isFinite()) return EaveState.Failed("bay_width_nan", 0, nowMs)
        if (bayWidth <= 0.0) return EaveState.Failed("bay_width_invalid", 0, nowMs)
        if (!columnHeight.isFinite()) return EaveState.Failed("column_height_nan", 1, nowMs)
        if (columnHeight <= 0.0) return EaveState.Failed("column_height_invalid", 1, nowMs)
        if (grade < GRADE_MIN || grade > GRADE_MAX) {
            return EaveState.Failed("grade_out_of_range", -1, nowMs)
        }

        val depth = GRADE_DEPTH[grade - 1]
        val width = depth * BEAM_WIDTH_RATIO
        val overhang = columnHeight * OVERHANG_RATIO
        val riseRatio = riseRatioOf(bayWidth)
        val rise = columnHeight * riseRatio
        val curve = buildCurve(rise)

        val model = EaveModel(
            bayWidth = bayWidth,
            columnHeight = columnHeight,
            grade = grade,
            beamWidth = width,
            beamDepth = depth,
            overhang = overhang,
            rise = rise,
            curve = curve,
            nowMs = nowMs,
        )

        // 降级判定按风险高低排序：先判开间过窄，再过宽，最后柱高偏矮；命中首条即返回。
        if (bayWidth < NARROW_BAY) return EaveState.Degraded(model, "bay_too_narrow")
        if (bayWidth > WIDE_BAY) return EaveState.Degraded(model, "bay_too_wide")
        if (columnHeight < SHORT_COLUMN) return EaveState.Degraded(model, "column_too_short")
        return EaveState.Ready(model)
    }

    /**
     * 举高比例按开间档位取：小跨屋盖举折缓，大跨屋盖举折陡。
     * 适用条件：仅作初估；正式举折还需按椽数与屋架道数复核。
     */
    private fun riseRatioOf(bayWidth: Double): Double = when {
        bayWidth <= 3.0 -> 0.30
        bayWidth <= 4.5 -> 0.35
        else -> 0.40
    }

    /**
     * 生成举折采样点：x 自 0 至 1 等分，y 按二次下折曲线起举。
     * 为什么用二次曲线：法式举折是逐椽折下的折线，二次曲线在采样点间平滑逼近，
     * 既保留檐缓脊陡的走势，又不会在采样数少时出现尖折。
     */
    private fun buildCurve(rise: Double): List<EavePoint> {
        return List(CURVE_SAMPLES) { i ->
            val x = i.toDouble() / (CURVE_SAMPLES - 1)
            val y = rise * (1.0 - (1.0 - x).pow(2))
            EavePoint(x = x, y = y)
        }
    }
}
