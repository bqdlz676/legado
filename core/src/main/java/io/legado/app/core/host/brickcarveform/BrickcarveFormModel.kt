package io.legado.app.core.host.brickcarveform

/**
 * 砖坯形制包（brickcarveform）数据模型。
 *
 * 口径：输入砖面宽/高、坯厚、纹样密度，折算可剔料量、需砖数、拼缝数。
 * 本文件只承载规格、结果、状态与事件的不可变定义，不含计算流程；
 * 计算集中在 Host，便于逐项校验与幂等重算。
 */

// 错误码常量：越界一律返回携带错误码的状态对象，不抛异常；
// 调用方按 code 分支兜底，不依赖 try/catch。
const val BRICKCARVE_FORM_OK = 0
const val BRICKCARVE_FORM_ERR_WIDTH_NONPOSITIVE = 1
const val BRICKCARVE_FORM_ERR_HEIGHT_NONPOSITIVE = 2
const val BRICKCARVE_FORM_ERR_THICKNESS_NONPOSITIVE = 3
const val BRICKCARVE_FORM_ERR_DENSITY_OUT_OF_RANGE = 4
const val BRICKCARVE_FORM_ERR_NAN = 5
const val BRICKCARVE_FORM_ERR_INFINITE = 6
const val BRICKCARVE_FORM_ERR_UNDERSIZE = 7
const val BRICKCARVE_FORM_ERR_OVERSIZE = 8

// 标准青砖基准规格（单位 cm）：传统条砖常见 24×12，坯厚约 4。
// 该常量作为折算需砖数的除数，定义处保证为正值；Host 计算前仍会复核，
// 双保险避免除零。
const val FORM_STANDARD_WIDTH_CM = 24.0
const val FORM_STANDARD_HEIGHT_CM = 12.0

// 纹样密度合法区间：0 表示素面无纹，1 表示满幅纹样；
// 区间外（含负数、大于 1）判非法。密度是比例量，不允许放大到体积外。
const val FORM_DENSITY_MIN = 0.0
const val FORM_DENSITY_MAX = 1.0

// 砖坯外形可行域：小于下限不足以成坯，大于上限超出单窑装坯尺度。
// 与非正校验分开：非正是量纲错误，越界是工艺尺度错误，兜底文案不同。
const val FORM_MIN_WIDTH_CM = 0.5
const val FORM_MIN_HEIGHT_CM = 0.5
const val FORM_MIN_THICKNESS_CM = 0.5
const val FORM_MAX_WIDTH_CM = 500.0
const val FORM_MAX_HEIGHT_CM = 500.0
const val FORM_MAX_THICKNESS_CM = 50.0

/** 输入规格：砖面宽/高（cm）、坯厚（cm）、纹样密度（0..1）。 */
data class BrickcarveFormSpec(
    val widthCm: Double,
    val heightCm: Double,
    val thicknessCm: Double,
    val density: Double
)

/**
 * 排布结果：列数、排数与拼缝数。
 * 列/排由成品一边相对标准砖边长向上取整得到，拼缝在两者之间折算。
 */
data class BrickcarveFormLayout(
    val colCount: Int,
    val rowCount: Int,
    val jointCount: Int
)

/**
 * 折算结果：砖面面积、坯体体积、可剔料量（cm³）、需砖数与排布明细。
 * 字段全部为确定值，非法输入不会构造本对象。
 */
data class BrickcarveFormResult(
    val faceAreaCm2: Double,
    val rawVolumeCm3: Double,
    val carvableVolumeCm3: Double,
    val brickCount: Int,
    val layout: BrickcarveFormLayout
)

/**
 * 状态密封体：
 * Ready 为计算成功；Invalid 为入参越界，错误码与原因随状态返回。
 * 不设空态对象——尚未输入时 Host 给出携带初始错误码的 Invalid。
 */
sealed class BrickcarveFormState {

    /** 成功态：保留原始规格与折算结果，便于回显与统计快照。 */
    data class Ready(
        val spec: BrickcarveFormSpec,
        val result: BrickcarveFormResult
    ) : BrickcarveFormState()

    /** 非法态：errorCode 对应上方常量，reason 为中文说明，供兜底界面展示。 */
    data class Invalid(
        val errorCode: Int,
        val reason: String
    ) : BrickcarveFormState()
}

/** 事件：重算携带新规格；复位无载荷（data object 不带括号）。 */
sealed class BrickcarveFormEvent {

    /** 以新规格触发一次完整折算。 */
    data class Recompute(val spec: BrickcarveFormSpec) : BrickcarveFormEvent()

    /** 清空最近状态，回到初始非法态。 */
    data object Reset : BrickcarveFormEvent()
}
