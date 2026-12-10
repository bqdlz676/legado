package io.legado.app.core.host.staffheadstep

// 装柄分阶模型：按杖径把毛坯切五道工序——选材 / 校直 / 削杖头 / 装柄 / 包铜箍。
// 为什么按杖径分阶：杖径决定削量与握持直径，径大的毛坯先走粗加工，径小的直接进细作；
// 同一根杖在同一阶内闭环，不跨阶返工。
// 边界归属写死：恰落在 12 / 18 / 24 / 32 mm 边界值上的杖，归低阶（≤ 边界进当前阶）。
// 理由：卡尺贴边读数时按细径处理，低阶工序保留复检余量；若贴边即归高阶，细坯会被提前
// 送入削/装工序，校直缺陷来不及拦截，返工量更大。

/** 四档杖径边界（毫米）：相邻两阶以一条边界分隔，共四条边界切出五阶。 */
object StaffheadStepLimits {
    const val BOUNDARY_1_MM = 12.0
    const val BOUNDARY_2_MM = 18.0
    const val BOUNDARY_3_MM = 24.0
    const val BOUNDARY_4_MM = 32.0
    // 直径下限（毫米）：低于 1 mm 属细丝，不是杖材。
    const val MIN_DIAMETER_MM = 1.0
    // 直径上限（毫米）：高于 80 mm 属柱料，不进手杖装柄线。
    const val MAX_DIAMETER_MM = 80.0
}

/** 分阶输入：杖径以毫米计，与卡尺读数口径一致。 */
data class StaffheadStepInput(val diameterMm: Double)

/** 单道工序的静态描述：区间下界开放注明，上界按低阶归属规则闭合在本阶；
 *  allowanceMm 为本阶计划削量，tool 为主用工具，inspection 为本阶出厂复检要点。 */
data class StaffheadStepStage(
    val index: Int,
    val name: String,
    val lowerMm: Double,
    val upperMm: Double,
    val allowanceMm: Double,
    val standardMinutes: Double,
    val tool: String,
    val inspection: String,
    val action: String
)

/** 边界台账：一条边界分隔低阶与高阶，valueMm 为分界值，归属规则为值归低阶。 */
data class StaffheadBoundary(
    val valueMm: Double,
    val lowerStage: Int,
    val upperStage: Int,
    val note: String
)

/** 分阶输出：非法入参回错误码，阶号回 0，文案说明判定理由；工艺字段随合法阶一并带出。 */
data class StaffheadStepResult(
    val code: String,
    val stageIndex: Int,
    val stageName: String,
    val diameterMm: Double,
    val lowerMm: Double,
    val upperMm: Double,
    val allowanceMm: Double,
    val standardMinutes: Double,
    val tool: String,
    val inspection: String,
    val action: String,
    val message: String
)

/** 错误码表：与 Host 校验分支一一对应。 */
object StaffheadStepCodes {
    const val OK = "OK"
    const val ERR_NAN = "ERR_NAN"
    const val ERR_NON_POSITIVE = "ERR_NON_POSITIVE"
    const val ERR_OUT_OF_RANGE = "ERR_OUT_OF_RANGE"
}
