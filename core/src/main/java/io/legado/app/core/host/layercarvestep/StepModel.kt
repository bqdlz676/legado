package io.legado.app.core.host.layercarvestep

// 分层刻阶模型：五档刻深分级（留青/浅刻/深刻/透雕/打磨）。
// 模型只定义枚举、边界常量与结果信封，落阶判定逻辑落在 Host，区间宽度口径落在 Stats。

/** 五阶刻法；枚举顺序即刻深由浅到深，落阶索引与之一一对应。
 *  打磨排在最末：超过透雕极限深度的刻痕按修整阶兜底，不再继续细分。
 *  tool 为该阶常用刀具提示，severity 为阶序权重，越深序号越大。 */
enum class StepGrade(
    val label: String,
    val tool: String,
    val severity: Int
) {
    LIU_QING("留青", "平刀", 0),
    QIAN_KE("浅刻", "斜口刀", 1),
    SHEN_KE("深刻", "圆刀", 2),
    TOU_DIAO("透雕", "钢丝锯", 3),
    DA_MO("打磨", "砂纸", 4);
}

/** 错误码口径：0 通过，1 刻深为负，2 刻深非有限值，3 刻深超测量上限。
 *  负数与 NaN 分开记码：负数多为录入符号错误，NaN 多为传感器缺值，复盘路径不同。 */
object StepCode {
    const val OK = 0
    const val ERR_DEPTH_NEGATIVE = 1
    const val ERR_DEPTH_NON_FINITE = 2
    const val ERR_DEPTH_OVER_MAX = 3
}

/** 刻深边界常量（毫米）。四档边界把五阶切开：
 *  B1 留青/浅刻，B2 浅刻/深刻，B3 深刻/透雕，B4 透雕/打磨。 */
object StepBound {
    const val B1 = 0.3
    const val B2 = 0.8
    const val B3 = 1.5
    const val B4 = 2.5

    /** 合法刻深上限：超过即视为测量异常，不强行落阶。 */
    const val DEPTH_MAX = 10.0

    /** 阶数固定为五；新增阶必须先改枚举与边界表，再改判定分支。 */
    const val GRADE_COUNT = 5
}

/** 批次落阶汇总：通过/退回件数、各阶计数与最深一阶。
 *  最深一阶在空批次时回落留青，保证字段非空可序列化。 */
data class StepBatchSummary(
    val total: Int,
    val accepted: Int,
    val rejected: Int,
    val gradeCounts: Map<StepGrade, Int>,
    val deepest: StepGrade
)

/** 阶档描述符：阶枚举、区间端点与常用刀具，供刻度条与题材选配一次取全。
 *  区间口径与 StepStatsCalculator 一致，描述符不另设边界值。 */
data class StepBandDesc(
    val grade: StepGrade,
    val lower: Double,
    val upper: Double,
    val tool: String
)

/** 刻阶入参：单条刻痕的刻深。 */
data class StepInput(val depth: Double)

/** 刻阶派生结果：落阶枚举、阶索引、所在区间上下界与区间宽度。
 *  非法入参时回落为留青阶零区间，保证信封恒非空。 */
data class StepStats(
    val grade: StepGrade,
    val bandIndex: Int,
    val lowerBound: Double,
    val upperBound: Double,
    val bandWidth: Double
)

/** 刻阶结果信封：code 判读口径，message 记录原因，stats 恒非空。 */
data class StepResult(
    val code: Int,
    val message: String,
    val stats: StepStats
)
