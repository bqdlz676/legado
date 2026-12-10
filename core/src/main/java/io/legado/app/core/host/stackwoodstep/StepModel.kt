package io.legado.app.core.host.stackwoodstep

/**
 * 焖烧分阶注记：按窑温把一次烧炭切为五阶，给出四档温度边界与落阶判定。
 * 阶序沿升温方向推进：备柴 → 装窑 → 点火 → 焖窑 → 出炭。
 */

/** 分阶判定状态码：越界给码不抛异常。 */
object StepCode {
    /** 温度有效，落阶完成。 */
    const val OK = 0

    /** 温度为 NaN，无法比较落阶。 */
    const val ERR_NAN = 1

    /** 温度低于绝对零度，物理上不成立。 */
    const val ERR_ABS_ZERO = 2

    /** 温度为无穷大：非有限读数，无法比较温区落阶。 */
    const val ERR_INFINITE = 3
}

/** 四档窑温边界（摄氏度）：相邻两阶之间的分界值。 */
object StepBoundary {
    /** 常温与装窑段分界：窑温升到 40℃ 以上视为开始装窑烘膛。 */
    const val B1 = 40.0

    /** 装窑与点火分界：150℃ 以上柴捆进入起火段。 */
    const val B2 = 150.0

    /** 点火与焖窑分界：350℃ 以上进入闭窑焖烧段。 */
    const val B3 = 350.0

    /** 焖窑与出炭分界：550℃ 以上达到成炭出窑段。 */
    const val B4 = 550.0

    /** 绝对零度下限（摄氏度）：低于此值的读数视为仪表故障。 */
    const val ABS_ZERO = -273.15
}

/**
 * 烧炭五阶。
 * @param label 工序名，供工艺注记直读
 * @param order 阶序编号，0 起沿升温方向递增
 */
enum class StepStage(val label: String, val order: Int) {
    /** 备柴：常温备料、劈柴晾燥，窑体未升温。 */
    PREP("备柴", 0),

    /** 装窑：柴捆入窑、烘膛排湿。 */
    LOAD("装窑", 1),

    /** 点火：明火引燃，挥发份析出。 */
    IGNITE("点火", 2),

    /** 焖窑：闭窑缺氧焖烧，木质转化为炭。 */
    SMOTHER("焖窑", 3),

    /** 出炭：高温成炭，熄火出窑。 */
    EXTRACT("出炭", 4),
}

/**
 * 落阶结果。
 * @param status 见 [StepCode]
 * @param stage 判定落入的工序阶
 * @param tierLabel 温度档文字注记
 * @param temperatureC 入参温度（摄氏度），非法值保留原值以便留痕
 * @param nextThresholdC 距下一阶的边界温度；末阶取 0 表示无下一阶
 * @param message 判定说明
 */
data class StepResult(
    val status: Int,
    val stage: StepStage,
    val tierLabel: String,
    val temperatureC: Double,
    val nextThresholdC: Double,
    val message: String,
)
