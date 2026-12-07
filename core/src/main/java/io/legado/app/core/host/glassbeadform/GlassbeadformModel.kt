package io.legado.app.core.host.glassbeadform

/**
 * 琉璃料器·料坯形制包。
 * 口径：吹制成形阶的料坯几何与物料衡算——由料团重、壁厚、外径推算可吹容积、
 * 需料量与成器直径；只做琉璃工艺注记，不碰窑器、窑具、窑变口径。
 * 本包为纯 JVM 纯函数件，不读系统时钟、不做 IO、不依赖平台类型。
 */

/** 料坯输入三元组；字段保留原始测量值，合法性与兜底由 Host 收口。 */
data class FormInput(
    val massG: Double,
    val wallMm: Double,
    val diameterMm: Double
)

/**
 * 形制计算结果。
 * code 非 0 时各数值字段落确定性兜底值（0.0 或边界值），不抛异常、不返 null。
 */
data class FormResult(
    val code: Int,
    val message: String,
    val blowVolumeCm3: Double,
    val innerRadiusMm: Double,
    val crossSectionMm2: Double,
    val outerSurfaceMm2: Double,
    val shellVolumeCm3: Double,
    val neededMassG: Double,
    val supplyMarginG: Double,
    val marginRatio: Double,
    val supplyGrade: String,
    val finishedDiameterMm: Double,
    val wallRatio: Double,
    val thinWallOk: Boolean,
    val riskFlag: Boolean,
    val valid: Boolean
)

/** 错误码；用整数承载便于跨层对账，人类可读文案在 Host 内装配。 */
enum class FormCode(val code: Int) {
    OK(0),
    ERR_MASS_NAN(1),
    ERR_MASS_NONPOS(2),
    ERR_MASS_RANGE(3),
    ERR_WALL_NAN(4),
    ERR_WALL_NONPOS(5),
    ERR_WALL_RANGE(6),
    ERR_DIAM_NAN(7),
    ERR_DIAM_NONPOS(8),
    ERR_DIAM_RANGE(9),
    ERR_WALL_GE_DIAM(10),
    ERR_DIV_ZERO(11)
}

/** 边界与物性常量集中收口；接线侧不应在外部复刻一份数值口径。 */
object FormBounds {
    /** 钠钙琉璃典型密度 g/cm³；密度偏差线性放大需料量误差，取行业中值 2.5。 */
    const val GLASS_DENSITY: Double = 2.5
    /** 料团重可行区间 g；下限对应小料珠，上限对应大型摆件料坯。 */
    const val MASS_MIN: Double = 0.01
    const val MASS_MAX: Double = 100000.0
    /** 壁厚可行区间 mm；低于 0.1 吹制易穿，高于 20 成形器型过重。 */
    const val WALL_MIN: Double = 0.1
    const val WALL_MAX: Double = 20.0
    /** 外径可行区间 mm。 */
    const val DIAM_MIN: Double = 1.0
    const val DIAM_MAX: Double = 1000.0
    /** 内半径兜底下限 mm；小于此值视为内腔不可用。 */
    const val INNER_RADIUS_MIN: Double = 0.1
    /** 薄壁近似成立的壁厚/外半径比上限；超过则成器直径按近似值看待。 */
    const val THIN_WALL_RATIO: Double = 0.2
    /** 除零保护兜底直径 mm；仅在分母异常时使用，正常路径不触发。 */
    const val FALLBACK_DIAM: Double = 0.0
    /** 裕度占需料量比例 ≥ 此值记余料；供料宽裕可留修坯余量。 */
    const val MARGIN_SURPLUS: Double = 0.1
    /** 裕度占需料量比例 ≤ 此值记缺料；吹制易出现薄点或穿底风险。 */
    const val MARGIN_SHORT: Double = -0.1
}

/** 供料分级：按裕度与需料量的比例分三档，供排料工序参考。 */
enum class SupplyGrade(val label: String) {
    SURPLUS("余料"),
    BALANCED("适中"),
    SHORT("缺料")
}
