package io.legado.app.core.host.stelaform

/**
 * 碑形（stelaform）口径：输入碑面尺寸与行列格，推算单字格宽高、可容字数与界格余量。
 *
 * 适用条件：面向方形或长方形碑面（横碑、竖碑均可），行列格为规则等距排布；
 * 不规则题名、画像石不纳入本模型。所有非法情况以错误码返回，Host 层不抛异常。
 */

/** 错误码枚举：每一种越界或非法入参对应一个确定码，便于上层分情形兜底。 */
enum class StelaFormCode(val code: String, val label: String) {
    OK("OK", "界格合法"),
    ZERO_DIMENSION("ZERO_DIMENSION", "碑面尺寸为零"),
    NEGATIVE_DIMENSION("NEGATIVE_DIMENSION", "碑面尺寸为负"),
    ZERO_GRID("ZERO_GRID", "行列格数为零"),
    NEGATIVE_GRID("NEGATIVE_GRID", "行列格数为负"),
    DENSE_CELL("DENSE_CELL", "单字格小于最小字格"),
    HUGE_DIMENSION("HUGE_DIMENSION", "碑面超出可核算上限"),
    MARGIN_OVERFLOW("MARGIN_OVERFLOW", "参考留边占满碑面"),
    NAN_INPUT("NAN_INPUT", "输入含非数值"),
    INTERNAL("INTERNAL", "未归类异常");

    /** 是否为合法结论：只有 OK 才参与排序、统计等后续业务。 */
    val isValid: Boolean get() = this == OK
}

/** 碑面原始录入：heightMm/widthMm 单位毫米，rows/cols 为竖向行与横向列。 */
data class StelaFormInput(
    val heightMm: Double,
    val widthMm: Double,
    val rows: Int,
    val cols: Int
)

/**
 * 推算结果：即使非法也返回确定对象，数值字段给兜底值，调用方先看 [StelaFormResult.valid]。
 *
 * @param cellWidthMm 单字格宽（碑面宽 / 列数）
 * @param cellHeightMm 单字格高（碑面高 / 行数）
 * @param capacity 可容字数 = 行 × 列
 * @param residualWidthMm 宽向界格余量：宽减去各列格宽之和，除不尽时留在残差里
 * @param residualHeightMm 高向界格余量：高减去各行格高之和
 * @param innerWidthMm 扣除两侧参考留边后的可用宽
 * @param innerHeightMm 扣除上下参考留边后的可用高
 * @param cellsPerSqCm 每平方厘米格数：衡量字面疏密，非法时为零
 * @param assumedMarginMm 四周参考留边：碑文通常不顶边刻字，此处给常量参考值
 */
data class StelaFormResult(
    val code: StelaFormCode,
    val heightMm: Double,
    val widthMm: Double,
    val rows: Int,
    val cols: Int,
    val cellWidthMm: Double,
    val cellHeightMm: Double,
    val capacity: Long,
    val residualWidthMm: Double,
    val residualHeightMm: Double,
    val innerWidthMm: Double,
    val innerHeightMm: Double,
    val cellsPerSqCm: Double,
    val assumedMarginMm: Double,
    val valid: Boolean,
    val note: String
) {
    companion object {
        /** 最小字格：普通碑文字面多在 6–12mm，低于 6mm 视为界格过密、刻写不清。 */
        const val MIN_CELL_MM: Double = 6.0

        /** 可核算碑面上限：100 米，超出基本是录入错位，先拦截再人工复核。 */
        const val MAX_DIMENSION_MM: Double = 100000.0

        /** 四周参考留边：仅作余量提示，不参与字格切分计算。 */
        const val DEFAULT_MARGIN_MM: Double = 10.0

        /** 近方形容差：格宽高比落在 1±0.15 内视为方格，适配碑行常见方正界格。 */
        const val SQUARE_TOLERANCE: Double = 0.15
    }
}
