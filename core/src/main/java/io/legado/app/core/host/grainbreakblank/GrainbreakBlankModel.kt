package io.legado.app.core.host.grainbreakblank

/**
 * 六种兜底模型：空砻盘、零谷层厚、负转速、参数全 NaN、极巨、极微六类输入，
 * 每一类都返回确定对象，对外不出现 null、不抛异常。本包只做碾米工艺兜底注记。
 */

// 合法区间与砻谷形制包口径一致：盘径 120–1200 毫米，层厚 0.5–30 毫米，转速 30–1200 转/分。
internal const val BLANK_DIAMETER_MIN_MM: Double = 120.0
internal const val BLANK_DIAMETER_MAX_MM: Double = 1200.0
internal const val BLANK_LAYER_MIN_MM: Double = 0.5
internal const val BLANK_LAYER_MAX_MM: Double = 30.0
internal const val BLANK_RPM_MIN: Double = 30.0
internal const val BLANK_RPM_MAX: Double = 1200.0

// 极巨兜底参考值：超上限时不按实参折算，只给一组标定上限参考量，避免数值溢出。
internal const val REF_CAPACITY_MAX: Double = 12.0
internal const val REF_BATCH_MAX: Double = 25.0
internal const val REF_POWER_MAX: Double = 7.5

// 极微兜底参考值：低于下限时给一组标定下限参考量，与零值明确区分。
internal const val REF_CAPACITY_MIN: Double = 0.05
internal const val REF_BATCH_MIN: Double = 0.1
internal const val REF_POWER_MIN: Double = 0.02

/** 六类兜底情形加正常态；code 同时作为错误码落库，label 供展示。 */
enum class GrainbreakBlankCase(val code: Int, val label: String) {
    OK(0, "正常"),
    EMPTY_DISK(1, "空砻盘"),
    ZERO_LAYER(2, "零谷层厚"),
    NEGATIVE_RPM(3, "负转速"),
    ALL_NAN(4, "参数全NaN"),
    OVER_MAX(5, "极巨"),
    UNDER_MIN(6, "极微")
}

/** 兜底入参：三项形制参数；任何非法形态都由宿主分类承接。 */
data class GrainbreakBlankSpec(
    val diameterMm: Double,
    val layerThicknessMm: Double,
    val rotationRpm: Double
)

/** 兜底结果：handled 表示已被确定性承接；三项出参在非法情形下给零值或标定参考值。 */
data class GrainbreakBlankOutcome(
    val caseCode: Int,
    val caseLabel: String,
    val handled: Boolean,
    val capacityIndex: Double,
    val batchKg: Double,
    val powerKw: Double,
    val referenceKind: String,
    val note: String
)

/** 宿主状态四态：Ready 正常；Degraded 已兜底承接；Empty 尚无入参；Failed 无法识别。 */
sealed interface GrainbreakBlankState {
    data class Ready(val outcome: GrainbreakBlankOutcome) : GrainbreakBlankState
    data class Degraded(val outcome: GrainbreakBlankOutcome) : GrainbreakBlankState
    data object Empty : GrainbreakBlankState
    data class Failed(val errCode: Int, val errLabel: String) : GrainbreakBlankState
}

/** 宿主动作：承接一组形制参数，或复位累计。 */
sealed interface GrainbreakBlankHostAction {
    data class Handle(val spec: GrainbreakBlankSpec) : GrainbreakBlankHostAction
    data object Reset : GrainbreakBlankHostAction
}
