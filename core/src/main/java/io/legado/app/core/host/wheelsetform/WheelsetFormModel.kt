package io.legado.app.core.host.wheelsetform

/**
 * 轮制几何输入注记。
 * 口径只做车制器物注记，不接入任何平台类型；四个量全部为双精度纯数值。
 *
 * 为什么轮径、轮距、轴长、轴载成组传入：
 * 转弯半径由轮距与轴长的几何关系决定，轮压由轴载与接地投影决定，
 * 拆开传参容易漏掉量纲约束，成组后 Host 一次校验完毕。
 *
 * 适用条件：单位统一为米与吨；若上游换算后单位不一致，必须在进入本 Host 之前归一。
 */
data class WheelsetFormInput(
    val wheelDiameter: Double,
    val wheelTrack: Double,
    val axleLength: Double,
    val axleLoad: Double
)

/**
 * 越界与非法入参的错误码。
 * 为什么用枚举码值而不是抛异常：调用方需要按码值走兜底渲染，
 * 异常会打断流水线且携带堆栈成本，纯函数返回码可幂等重试。
 */
enum class FormErrorCode {
    OK,
    E_NAN,
    E_INFINITE,
    E_NEGATIVE,
    E_ZERO,
    E_TRACK_EXCEED,
    E_OUT_OF_RANGE
}

/**
 * 校验结论：码值加可读说明。
 * message 仅用于排障与日志，任何判定逻辑都只认 code。
 */
data class FormCheck(
    val code: FormErrorCode,
    val message: String
)

/**
 * 物理量级上下限（米 / 吨）。
 * 下限取成人手推车尺度，上限取轨道车辆尺度；超出即判 E_OUT_OF_RANGE，
 * 避免把量纲错误（厘米当米）当成正常尺寸参与几何计算。
 */
object FormBounds {
    const val DIAMETER_MIN: Double = 0.10
    const val DIAMETER_MAX: Double = 3.00
    const val TRACK_MIN: Double = 0.30
    const val TRACK_MAX: Double = 2.50
    const val AXLE_MIN: Double = 0.20
    const val AXLE_MAX: Double = 4.00
    const val LOAD_MIN: Double = 0.0
    const val LOAD_MAX: Double = 50.0
}

/** 逐字段问题注记：字段名、错误码、说明，供上层按字段标红，不只给一个总码。 */
data class FormIssue(
    val field: String,
    val code: FormErrorCode,
    val message: String
)

/**
 * 参考基准尺寸（米 / 吨）：用于把绝对尺寸换算成相对参考的比值。
 * 为什么取常规轨道车尺度作基准：比值跨车型可比，绝对值只在同车型内有意义。
 */
object FormReference {
    const val DIAMETER_REF: Double = 0.84
    const val TRACK_REF: Double = 1.435
    const val AXLE_REF: Double = 2.0
    const val LOAD_REF: Double = 10.0
}

/** 字段名常量：校验与问题注记共用同一套命名，避免字符串散落。 */
object FormField {
    const val DIAMETER: String = "wheelDiameter"
    const val TRACK: String = "wheelTrack"
    const val AXLE: String = "axleLength"
    const val LOAD: String = "axleLoad"
}
