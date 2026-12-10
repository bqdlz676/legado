package io.legado.app.core.host.smotherpileblank

/**
 * 六种兜底注记：空窑体、零窑径、负装柴量、参数全 NaN、极巨超限、极微越下限。
 * 每种输入都返回确定对象：不返回 null、不抛异常，数值钳到默认或边界内。
 */

/** 兜底状态码。 */
object BlankCode {
    /** 入参正常，未触发兜底。 */
    const val OK = 0

    /** 触发兜底：入参异常，结果为钳制后的确定值。 */
    const val FALLBACK = 1
}

/** 六种兜底场景名，固定字面量便于统计与留痕。 */
object BlankScenario {
    /** 空窑体：三项参数全为零。 */
    const val EMPTY_BODY = "空窑体"

    /** 零窑径：窑径为零。 */
    const val ZERO_DIAMETER = "零窑径"

    /** 负装柴量：装柴量为负。 */
    const val NEGATIVE_WOOD = "负装柴量"

    /** 参数全 NaN：三项均为非数。 */
    const val ALL_NAN = "参数全NaN"

    /** 极巨：任一参数超出上限。 */
    const val HUGE = "极巨超限"

    /** 极微：任一正数参数低于下限。 */
    const val TINY = "极微越下限"

    /** 正常入参。 */
    const val NORMAL = "正常"
}

/** 兜底所用边界与默认值，与窑体形制口径保持一致。 */
object BlankConstant {
    const val DIAMETER_MIN = 0.1
    const val DIAMETER_MAX = 6.0
    const val HEIGHT_MIN = 0.1
    const val HEIGHT_MAX = 5.0
    const val WOOD_MIN = 0.0
    const val WOOD_MAX = 50000.0

    /** 缺省窑径（米）：兜底时给一个常见小窑口径。 */
    const val DEFAULT_DIAMETER = 1.2

    /** 缺省窑高（米）。 */
    const val DEFAULT_HEIGHT = 1.5

    /** 缺省装柴量（千克）。 */
    const val DEFAULT_WOOD = 800.0
}

/** 兜底入参。 */
data class BlankInput(
    val diameterM: Double,
    val heightM: Double,
    val woodLoadKg: Double,
)

/**
 * 兜底结果。
 * @param status 见 [BlankCode]
 * @param scenario 命中的场景名，见 [BlankScenario]
 * @param diameterM 钳制后的窑径
 * @param heightM 钳制后的窑高
 * @param woodLoadKg 钳制后的装柴量
 * @param clamped 是否经过钳制或补默认值
 * @param message 处置说明
 */
data class BlankResult(
    val status: Int,
    val scenario: String,
    val diameterM: Double,
    val heightM: Double,
    val woodLoadKg: Double,
    val clamped: Boolean,
    val message: String,
)
