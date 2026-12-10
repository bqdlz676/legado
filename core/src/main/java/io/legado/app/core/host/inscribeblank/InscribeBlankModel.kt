package io.legado.app.core.host.inscribeblank

/**
 * 空态兜底（inscribeblank）口径：六种残缺输入各返回确定对象，不许 null、不许崩。
 *
 * 覆盖情形：空格格、零行、负宽、全 NaN、极巨、极微；
 * 每种情形都有固定兜底值与标记位，上层可据 [InscribeBlankResult.fallbackApplied] 区分原始值与兜底值。
 */

/** 输入情形枚举：NORMAL 为正常录入，其余六种为被兜底的残缺态。 */
enum class InscribeBlankKind(val label: String) {
    NORMAL("正常"),
    BLANK_GRID("空格格"),
    ZERO_ROW("零行"),
    NEGATIVE_WIDTH("负宽"),
    ALL_NAN("全非数值"),
    HUGE("极巨"),
    TINY("极微");

    /** 是否触发了兜底：非 NORMAL 一律视为兜底态。 */
    val needsFallback: Boolean get() = this != NORMAL

    companion object {
        /** 六种被兜底的残缺情形，顺序即录入排查顺序。 */
        val FALLBACK_KINDS: List<InscribeBlankKind> =
            listOf(BLANK_GRID, ZERO_ROW, NEGATIVE_WIDTH, ALL_NAN, HUGE, TINY)
    }
}

/** 批量兜底用的原始录入：字段口径与 Host.guard 入参一一对应。 */
data class InscribeBlankInput(
    val heightMm: Double,
    val widthMm: Double,
    val rows: Int,
    val cols: Int,
    val rate: Double
)

/**
 * 兜底结果：所有数值字段都有确定取值，可被安全聚合与展示。
 *
 * @param safeHeightMm 兜底后的碑高（毫米）
 * @param safeWidthMm 兜底后的碑宽（毫米）
 * @param safeRows 兜底后的行数（恒 ≥1）
 * @param safeCols 兜底后的列数（恒 ≥1）
 * @param normalizedRate 归一化后的可读率，恒落在 [0,1]
 * @param fallbackApplied 是否替换过原始值
 * @param message 情形说明与兜底动作
 */
data class InscribeBlankResult(
    val kind: InscribeBlankKind,
    val safeHeightMm: Double,
    val safeWidthMm: Double,
    val safeRows: Int,
    val safeCols: Int,
    val normalizedRate: Double,
    val fallbackApplied: Boolean,
    val message: String
) {
    companion object {
        /** 非数值尺寸兜底：取常见碑面中值 500mm，不参与真实测量。 */
        const val DEFAULT_DIMENSION_MM: Double = 500.0

        /** 极巨尺寸上限：100 米，超出按上限钳制。 */
        const val MAX_DIMENSION_MM: Double = 100000.0

        /** 极微尺寸下限：1 微米，低于此视为录入丢精度。 */
        const val MIN_DIMENSION_MM: Double = 1e-6

        /** 极巨格数上限：万级行列已属罕见，超出钳制到此。 */
        const val MAX_GRID: Int = 10000

        /** 安全格数下限：兜底后行列至少为一，保证结果可切一格。 */
        const val MIN_GRID: Int = 1

        /** 可读率中性值：非数值率取中性 0.5，不偏向可读或残泐。 */
        const val NEUTRAL_RATE: Double = 0.5
    }
}
