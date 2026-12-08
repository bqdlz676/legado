package io.legado.app.core.host.kilncrackblank

import kotlin.math.isNaN

/**
 * 六种输入兜底注记（kilncrackblank）。
 * 空碗身、零口径、负底径、全 NaN、极巨、极微六类异常输入各自返回确定对象，
 * 不返回 null，不抛异常；兜底后的尺寸落在合法区间内，可供下游工序直接使用。
 * 适用条件：本件只做输入纠偏与钳制，不替代形制换算；换算仍交 potterybowlform 一类宿主完成。
 */

/** 兜底输入规格：三个外廓尺寸毫米，允许零、负、NaN、越界等任意取值。 */
data class KilncrackblankSpec(
    val rimDiameterMm: Double,
    val footDiameterMm: Double,
    val heightMm: Double
) {
    /** 三尺寸全零：录入界面的空占位。 */
    fun isAllZero(): Boolean =
        rimDiameterMm == 0.0 && footDiameterMm == 0.0 && heightMm == 0.0

    /** 三尺寸全 NaN：表单未绑定数值的典型状态。 */
    fun isAllNan(): Boolean =
        rimDiameterMm.isNaN() && footDiameterMm.isNaN() && heightMm.isNaN()

    /** 任一尺寸为零：零值在器形上不成立，单独识别供定向兜底。 */
    fun anyZero(): Boolean =
        rimDiameterMm == 0.0 || footDiameterMm == 0.0 || heightMm == 0.0

    /** 任一尺寸为负：负尺寸多为录入符号错误，取绝对值后再钳制。 */
    fun anyNegative(): Boolean =
        rimDiameterMm < 0.0 || footDiameterMm < 0.0 || heightMm < 0.0

    /** 任一尺寸超上限：极巨输入钳到上限。 */
    fun anyOverMax(): Boolean =
        rimDiameterMm > KilncrackblankBounds.MAX_MM ||
            footDiameterMm > KilncrackblankBounds.MAX_MM ||
            heightMm > KilncrackblankBounds.MAX_MM

    /** 任一尺寸低于下限（正值过小）：极微输入钳到下限。 */
    fun anyUnderMin(): Boolean =
        rimDiameterMm < KilncrackblankBounds.MIN_MM ||
            footDiameterMm < KilncrackblankBounds.MIN_MM ||
            heightMm < KilncrackblankBounds.MIN_MM

    /** 是否为正常入参：无 NaN、无零、无负、不越界；与宿主 VALID 判定同源。 */
    fun isNormal(): Boolean = !hasAnyNan() && !anyZero() && !anyNegative() &&
        !anyOverMax() && !anyUnderMin()

    /** 任一尺寸为 NaN：混合 NaN 归入极微兜底分支。 */
    private fun hasAnyNan(): Boolean =
        rimDiameterMm.isNaN() || footDiameterMm.isNaN() || heightMm.isNaN()
}

/** 兜底类别：六种异常各一类，VALID 表示正常入参原样通过。 */
enum class FallbackKind(val label: String) {
    /** 正常入参，无需兜底。 */
    VALID("正常"),

    /** 空碗身：三尺寸全零。 */
    EMPTY_BODY("空碗身"),

    /** 零口径：口径为零。 */
    ZERO_RIM("零口径"),

    /** 负底径：底径为负。 */
    NEGATIVE_FOOT("负底径"),

    /** 参数全 NaN。 */
    ALL_NAN("全NaN"),

    /** 极巨：任一尺寸超过上限。 */
    OVERSIZE("极巨"),

    /** 极微：任一尺寸低于下限（正值过小）。 */
    UNDERSIZE("极微");

    /** 是否需要套默认碗型：占位态没有可挽救的测量值，直接补全默认尺寸。 */
    fun needsDefault(): Boolean = this == EMPTY_BODY || this == ALL_NAN
}

/** 兜底结果：原始规格、类别、纠偏后三尺寸、是否经过兜底与中文说明。 */
data class BlankOutcome(
    val original: KilncrackblankSpec,
    val kind: FallbackKind,
    val recoveredRimMm: Double,
    val recoveredFootMm: Double,
    val recoveredHeightMm: Double,
    val recovered: Boolean,
    val note: String
) {
    /** 是否套了默认碗型：占位态补全的尺寸与测量值无关，统计时单列。 */
    fun usedDefault(): Boolean = kind.needsDefault()
}

/** 宿主状态：Recovered 包裹确定结果；Empty 表示尚未收到规格。 */
sealed class KilncrackblankState {
    /** 兜底完成：结果对象必然存在，调用方无需判空。 */
    data class Recovered(val outcome: BlankOutcome) : KilncrackblankState()

    /** 初始空态。 */
    data object Empty : KilncrackblankState()
}

/** 宿主事件：Guard 执行一次兜底判定，Reset 回到空态。 */
sealed class KilncrackblankEvent {
    data class Guard(val spec: KilncrackblankSpec) : KilncrackblankEvent()
    data object Reset : KilncrackblankEvent()
}

/** 兜底常量：合法区间与默认碗型尺寸。 */
object KilncrackblankBounds {
    /** 尺寸下限（毫米）：低于此值按极微钳到下限。 */
    const val MIN_MM: Double = 20.0

    /** 尺寸上限（毫米）：高于此值按极巨钳到上限。 */
    const val MAX_MM: Double = 400.0

    /** 空碗身与全 NaN 兜底默认口径（毫米）。 */
    const val DEFAULT_RIM_MM: Double = 120.0

    /** 空碗身与全 NaN 兜底默认底径（毫米）。 */
    const val DEFAULT_FOOT_MM: Double = 60.0

    /** 空碗身与全 NaN 兜底默认高度（毫米）。 */
    const val DEFAULT_HEIGHT_MM: Double = 70.0

    /** 合法尺寸区间描述，供报错与界面参考取用。 */
    fun rangeText(): String = "[$MIN_MM, $MAX_MM] 毫米"

    /** 默认碗型尺寸描述，占位态补全后回显用。 */
    fun defaultText(): String = "口径 $DEFAULT_RIM_MM，底径 $DEFAULT_FOOT_MM，高 $DEFAULT_HEIGHT_MM"
}
