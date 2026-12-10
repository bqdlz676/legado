package io.legado.app.core.host.ricehullerform

/**
 * 砻盘形制模型：把砻谷机砻盘的几何与运动参数折算成脱壳能力、单次处理量与需动力。
 * 为什么只做纯数值折算：本包属于碾米工艺注记，绕开农事、仓场、仓储、水磨四组既有包，
 * 入参出参全部可重放，不接外部数据源、不取系统钟、不取随机数。
 */

// 砻盘径下限/上限（毫米）：小于 120 为家用小砻盘，大于 1200 超出立式砻盘常规规格，均判非法。
const val FORM_DIAMETER_MIN_MM: Double = 120.0
const val FORM_DIAMETER_MAX_MM: Double = 1200.0

// 谷层厚下限/上限（毫米）：过薄料流断流，过厚挤压不透，均无法形成稳定脱壳层。
const val FORM_LAYER_MIN_MM: Double = 0.5
const val FORM_LAYER_MAX_MM: Double = 30.0

// 转速下限/上限（转/分）：低于 30 转不起离心抛料，高于 1200 转进入碾辊线速度危险区。
const val FORM_RPM_MIN: Double = 30.0
const val FORM_RPM_MAX: Double = 1200.0

// 谷粒容重（克/立方厘米）：稻谷散装容重取 0.56，用于把盘上料层体积折算成单次处理量。
internal const val GRAIN_BULK_DENSITY_G_PER_CM3: Double = 0.56

// 填充系数：料层在盘面上并未铺满实层，按 0.82 折算有效持料面积，避免处理量虚高。
internal const val FILL_FACTOR: Double = 0.82

// 传动效率与功率裕量：动力折算保留 1.25 倍裕量，避免标定功率贴着脱壳峰值跑。
internal const val DRIVE_EFFICIENCY: Double = 0.85
internal const val POWER_MARGIN: Double = 1.25

// 贴边带宽（比例）：参数落在限值 5% 以内视为 Degraded，提示选型偏紧但仍可运行。
internal const val NEAR_EDGE_RATIO: Double = 0.05

// 脱壳能力评级阈值：指数低于 0.8 偏松，0.8–1.5 适中，1.5–3.0 贴边，3.0 以上超差。
internal const val GRADE_STEADY_MIN: Double = 0.8
internal const val GRADE_TIGHT_MIN: Double = 1.5
internal const val GRADE_OVER_MIN: Double = 3.0

/** 形制入参：砻盘径、谷层厚、转速；调用方负责传入有限数值，非法值由宿主判错误码。 */
data class RicehullerFormSpec(
    val diameterMm: Double,
    val layerThicknessMm: Double,
    val rotationRpm: Double
)

/** 错误码：越界与非数值各占一位，宿主只返码不抛异常，便于上层按码做兜底展示。 */
enum class RicehullerFormErr(val code: Int, val label: String) {
    OK(0, "正常"),
    ERR_DIAMETER(1, "砻盘径越界"),
    ERR_LAYER(2, "谷层厚越界"),
    ERR_RPM(3, "转速越界"),
    ERR_NAN(4, "参数含非数值"),
    ERR_ZERO_DIV(5, "防除零触发")
}

/** 脱壳能力评级：按能力指数分档，仅作选型参考，不改变折算出参。 */
enum class RicehullerFormGrade(val label: String) {
    LOOSE("宽松"),
    STEADY("适中"),
    TIGHT("贴边"),
    OVER("超差")
}

/** 形制折算结果：三项出参全部给确定数值，非法时退零值并带错误码，对外不出现 null。 */
data class RicehullerFormOutcome(
    val errCode: Int,
    val errLabel: String,
    val capacityIndex: Double,
    val batchKg: Double,
    val powerKw: Double,
    val areaM2: Double,
    val rimSpeedMps: Double,
    val gradeLabel: String
)

/**
 * 单项参数贴边报告：各参数距上下限的余量比例，越接近 0 越贴边。
 * 为什么单独成件：复盘选型时要看出是盘径偏紧还是转速偏紧，一个总指数定位不到单项。
 */
data class RicehullerFormMargin(
    val diameterLoRatio: Double,
    val diameterHiRatio: Double,
    val layerLoRatio: Double,
    val layerHiRatio: Double,
    val rpmLoRatio: Double,
    val rpmHiRatio: Double
)

/**
 * 单字段判定报告：三项入参各自是否在合法区间、是否命中非数值兜底。
 * 为什么按字段出布尔：上层表单要逐格标红，不能只给一个总错误码。
 */
data class RicehullerFormFieldReport(
    val diameterValid: Boolean,
    val layerValid: Boolean,
    val rpmValid: Boolean,
    val diameterIsNaN: Boolean,
    val layerIsNaN: Boolean,
    val rpmIsNaN: Boolean
)

/** 宿主状态四态：Ready 折算正常；Degraded 参数贴边可用；Empty 尚无入参；Failed 非法入参。 */
sealed interface RicehullerFormState {
    data class Ready(val outcome: RicehullerFormOutcome) : RicehullerFormState
    data class Degraded(val outcome: RicehullerFormOutcome) : RicehullerFormState
    data object Empty : RicehullerFormState
    data class Failed(val errCode: Int, val errLabel: String) : RicehullerFormState
}

/** 宿主动作：评估一组形制参数，或复位累计计数；Reset 为 data object，不带括号。 */
sealed interface RicehullerFormHostAction {
    data class Evaluate(val spec: RicehullerFormSpec) : RicehullerFormHostAction
    data object Reset : RicehullerFormHostAction
}
