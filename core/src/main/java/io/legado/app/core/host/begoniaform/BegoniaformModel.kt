package io.legado.app.core.host.begoniaform

/**
 * 海棠纹压印·瓣式模型：瓣数与花径换算为每瓣角、瓣尖半径与减瓣建议。
 * 纯 JVM、纯整数；不持有任何 UI / 平台类型，本包独立声明状态，不引用其他 host 包。
 */

/**
 * 瓣式换算结果快照。
 *
 * @property petalCount 瓣数（正整数）。
 * @property diameter 花径（整数毫米，正整数）。
 * @property anglePerPetal 每瓣角（百分度，36000 / 瓣数，用整数缩放避免浮点）。
 * @property tipRadius 瓣尖半径（花径折半，整数截断）。
 * @property reduceNeeded 是否需减瓣：每瓣角小于 30 度（3000 百分度）。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class FormModel(
    val petalCount: Int,
    val diameter: Int,
    val anglePerPetal: Int,
    val tipRadius: Int,
    val reduceNeeded: Boolean,
    val nowMs: Long,
)

/**
 * 瓣式四态：就绪 / 降级（可算但瓣偏密）/ 空态（输入缺失）/ 失败（输入非法）。
 * 禁 null 兜底：每个分支都落在一个具体子型上。
 */
sealed class FormState {

    /** 换算成立，瓣数在合理区间。 */
    data class Ready(val model: FormModel) : FormState()

    /** 结果可用，但瓣数过密需提示工艺风险。 */
    data class Degraded(val model: FormModel, val reason: String) : FormState()

    /** 输入缺项（瓣数为 0 或花径非正），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : FormState()

    /** 输入非法（负数、超上限），拒收。 */
    data class Failed(val reason: String, val nowMs: Long) : FormState()
}
