package io.legado.app.core.host.kilnrackblank

/**
 * 窑具空态兜底的数据模型（窑具注记）。
 * 适用条件：六类边界输入——空匣钵、零壁厚、负层数、全 NaN、极巨、极微——各返回确定对象。
 * 硬约束：任何分支不返回 null、不抛异常；字段钳制后全部为有限值。
 */

/**
 * 兜底错误码常量：与 Host 分支一一对应，统计层按码分拣。
 */
object RackCode {
    /** 正常入参。 */
    const val OK: Int = 0

    /** 空匣钵全零。 */
    const val EMPTY_ZERO: Int = 1

    /** 零壁厚告警。 */
    const val ZERO_WALL: Int = 2

    /** 负层数钳零。 */
    const val NEG_TIER: Int = 3

    /** 全 NaN 兜底。 */
    const val ALL_NAN: Int = 4

    /** 极巨钳顶。 */
    const val CLAMP_HUGE: Int = 5

    /** 极微钳底。 */
    const val CLAMP_TINY: Int = 6
}

/**
 * 兜底入参。
 * @param diameterMm 外径；@param heightMm 外高；@param wallMm 壁厚；@param tiers 堆叠层数；
 * @param yieldRate 成品率 0–1。非法值由 Host 钳制或兜底，不在模型内判断。
 */
data class RackBlankInput(
    val diameterMm: Double,
    val heightMm: Double,
    val wallMm: Double,
    val tiers: Int,
    val yieldRate: Double
)

/**
 * 兜底结果。
 * @param volumeMm3 钳制后内腔容积；@param tierLoad 层数乘成品率的装烧负荷。
 * @param volumeRatio 内腔容积占外廓容积之比；外廓为零时记零，用于判断钵体厚薄。
 * @param finite 钳制后全部字段是否有限；恒为 true，保留字段供下游断言。
 */
data class RackBlankResult(
    val code: Int,
    val message: String,
    val diameterMm: Double,
    val heightMm: Double,
    val wallMm: Double,
    val tiers: Int,
    val yieldRate: Double,
    val volumeMm3: Double,
    val tierLoad: Double,
    val volumeRatio: Double,
    val finite: Boolean
)

/**
 * 兜底常量：上限、epsilon 与默认值集中存放，便于按窑型复核。
 */
internal object RackBlankConst {
    /** 直径钳顶，毫米。 */
    const val MAX_DIAMETER_MM: Double = 2000.0

    /** 高度钳顶，毫米。 */
    const val MAX_HEIGHT_MM: Double = 1000.0

    /** 壁厚钳顶，毫米。 */
    const val MAX_WALL_MM: Double = 200.0

    /** 层数钳顶。 */
    const val MAX_TIER: Int = 100

    /** 正数下限：小于此值视为极微，钳到 epsilon。 */
    const val EPS: Double = 1e-6

    /** 全 NaN 兜底默认直径，毫米。 */
    const val DEFAULT_DIAMETER: Double = 100.0

    /** 全 NaN 兜底默认高度，毫米。 */
    const val DEFAULT_HEIGHT: Double = 80.0

    /** 全 NaN 兜底默认壁厚，毫米。 */
    const val DEFAULT_WALL: Double = 10.0

    /** 全 NaN 兜底默认层数。 */
    const val DEFAULT_TIER: Int = 1

    /** 全 NaN 兜底默认成品率。 */
    const val DEFAULT_YIELD: Double = 0.0
}
