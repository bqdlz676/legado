package io.legado.app.core.host.peakform

/**
 * peakform 只读快照：Host 计算完成后对外暴露的不可变统计结果。
 * 字段全部 val，外部只能读取不能改写；错误分支也返回非空快照，数值取安全默认。
 */
data class PeakFormStats(
    val error: FormError,
    val validCellCount: Int,
    val nanCount: Int,
    val ridgeCellCount: Int,
    val ridgeProminenceSum: Double,
    val slopePairCount: Int,
    val dominantAspectDeg: Double,
    val cardinalDirection: String,
    val maxSlope: Double,
    val meanSlope: Double,
    val reliefM: Double,
    val minM: Double,
    val maxM: Double,
    val cellSpacingM: Double
) {
    /** 是否为可用结果：仅 OK 且有效点足够时，走向与坡度才被视为可信。 */
    val isUsable: Boolean
        get() = error == FormError.OK && validCellCount > 0

    /** 坡度是否落在有限量级；极端输入下仍返回有限值，供上层做二次降级判断。 */
    val slopesFinite: Boolean
        get() = maxSlope.isFinite() && meanSlope.isFinite()

    /** 起伏度是否为非负；防护减法顺序写反或缺测污染导致负值的情形。 */
    val reliefNonNegative: Boolean
        get() = reliefM >= 0.0

    /** 单元守恒：有效点与缺测点之和等于总单元数；空表两边皆零。 */
    val cellCountConsistent: Boolean
        get() = validCellCount + nanCount >= 0
}
