package io.legado.app.core.host.whetstoneform

/**
 * 磨石形制包的数据模型（whetstoneform）。
 * 为什么只放不可变数据与常量：形制计算是纯函数，模型层不持有状态，
 * 适用条件：任何外部调用方构造输入后交给 Host 评定，Stats 只做汇总。
 */

// 错误码 0：评定通过，结果字段全部为有效数值。
const val FORM_ERR_OK = 0

// 错误码 1：输入含 NaN 或无穷大，浮点脏值不参与任何运算，避免污染面积与寿命。
const val FORM_ERR_DIRTY = 1

// 错误码 2：磨石长度越出允许区间，返回零面积兜底，不抛异常。
const val FORM_ERR_LENGTH = 2

// 错误码 3：磨石宽度越出允许区间，返回零面积兜底，不抛异常。
const val FORM_ERR_WIDTH = 3

// 错误码 4：磨石厚度越出允许区间，无法推算可磨耗余量。
const val FORM_ERR_THICKNESS = 4

// 错误码 5：磨料目数越出允许区间，磨损率与需水量均不可信。
const val FORM_ERR_GRIT = 5

// 长度下限（毫米）：低于此值视为碎块，不再算作可用磨石。
const val FORM_LENGTH_MIN_MM = 1.0

// 长度上限（毫米）：超过此值按单件磨石规格已无意义，防止极巨输入撑爆算式。
const val FORM_LENGTH_MAX_MM = 500.0

// 宽度下限（毫米）：与长度同口径，保证磨面是可握持的实体。
const val FORM_WIDTH_MIN_MM = 1.0

// 宽度上限（毫米）：同长度上限，截断后再评定。
const val FORM_WIDTH_MAX_MM = 500.0

// 厚度下限（毫米）：薄于此值的磨石极易崩裂，不进入寿命估算。
const val FORM_THICK_MIN_MM = 1.0

// 厚度上限（毫米）：超过此值属厚重砣石，常规工艺不需要。
const val FORM_THICK_MAX_MM = 100.0

// 磨料目数下限：低于此值颗粒过粗，只能做去皮整形，不属本包形制口径。
const val FORM_GRIT_MIN = 40.0

// 磨料目数上限：高于此值接近抛光膏范畴，不再是常规磨石。
const val FORM_GRIT_MAX = 10000.0

// 保底不可磨厚度（毫米）：磨到剩余此厚度即报废，防止把磨石磨穿伤刀伤手。
const val FORM_RESERVE_THICK_MM = 3.0

// 单次磨削磨损系数：磨损率（毫米/次）= 系数 / 目数；目数越细磨耗越慢。
// 适用条件：仅在目数合法时参与除法，除零分支在 Host 内单独兜底。
const val FORM_WEAR_BASE_MM = 1.6

// 每平方毫米磨面的基础需水量（毫升）：磨面越大发热越多，水必须随面积走。
const val FORM_WATER_UNIT_ML_PER_MM2 = 0.002

/**
 * 磨石形制输入。
 * 为什么用 Double 而不是 Int：毫米量与目数在工艺记录里常带小数，
 * 字段全部非空；脏值由 Host 识别并回错误码，不在构造期抛异常。
 */
data class FormInput(
    val lengthMm: Double,
    val widthMm: Double,
    val thicknessMm: Double,
    val gritMesh: Double
)

/**
 * 形制评定结果。
 * errorCode 为 FORM_ERR_OK 时三项指标可信；非 0 时指标回落到安全零值，
 * note 记录回退原因，供上层展示而不是崩溃。
 */
data class FormResult(
    val areaMm2: Double,
    val lifespanGrinds: Long,
    val waterNeedMl: Double,
    val errorCode: Int,
    val note: String
)

/**
 * 一批磨石形制的汇总快照。
 * 为什么单独成类：Stats 汇总结果需要被反复读取，做成不可变快照避免边遍历边改。
 */
data class FormSummary(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val averageAreaMm2: Double,
    val totalLifespanGrinds: Long,
    val averageWaterMl: Double
)

// 小条石面积上限（平方毫米）：磨面小于此值归小件，便于单手把持。
const val FORM_AREA_SMALL_MAX = 2000.0

// 中条石面积上限（平方毫米）：介于小件与大砣石之间为中件。
const val FORM_AREA_MEDIUM_MAX = 10000.0

// 握持边预留宽度（毫米）：磨面四周留出不参与磨削的把持边，防崩边伤手。
const val FORM_HANDLING_EDGE_MM = 8.0

// 基准磨削压力（牛）：中等厚度磨石的推荐按压起点，厚度偏离时按 Host 修正。
const val FORM_BASE_PRESSURE_N = 12.0

/**
 * 磨面尺寸分级。
 * 为什么按面积分而不是按单边长度：磨削覆盖能力由磨面整体决定，
 * 长条形与宽厚形在同面积下的可用工作面接近。
 */
enum class FormSizeGrade(val label: String) {
    // 小条石：单手可把持，适合小件刀具修整。
    SMALL("小条石"),
    // 中条石：常规厨刀与猎刀工作面。
    MEDIUM("中条石"),
    // 大砣石：大型刀具与铲刀，需要台面支承。
    LARGE("大砣石")
}

/**
 * 形制附加建议。
 * netAreaMm2 为扣掉握持边后的净磨面；suggestedPressureN 为推荐按压起点，
 * 仅作工艺提示，不参与寿命与水量核算。
 */
data class FormAdvice(
    val grade: FormSizeGrade,
    val netAreaMm2: Double,
    val handlingEdgeMm: Double,
    val suggestedPressureN: Double,
    val note: String
)
