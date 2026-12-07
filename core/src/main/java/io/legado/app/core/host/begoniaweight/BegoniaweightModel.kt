package io.legado.app.core.host.begoniaweight

/**
 * 海棠纹压印·压重模型：压深与纸厚换算凸高、压穿判定与建议压深。
 * 纯 JVM、纯整数；本包独立声明状态，不引用其他 host 包。
 */

/**
 * 压重换算结果快照。
 *
 * @property pressDepth 压深（整数毫米）。
 * @property paperThickness 纸厚（整数毫米）。
 * @property reliefHeight 凸高（纸厚 - 压深，未压穿时为正）。
 * @property punctured 是否压穿：压深超过纸厚的五分之三。
 * @property suggestedDepth 建议压深（纸厚的五分之三，整数截断）。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class WeightModel(
    val pressDepth: Int,
    val paperThickness: Int,
    val reliefHeight: Int,
    val punctured: Boolean,
    val suggestedDepth: Int,
    val nowMs: Long,
)

/**
 * 压重四态：就绪 / 降级（已触五分之三压穿线）/ 空态（纸厚缺失）/ 失败（非法或到底压穿）。
 * 禁 null 兜底：每个分支都落在一个具体子型上。
 */
sealed class WeightState {

    /** 压深在安全线内，换算成立。 */
    data class Ready(val model: WeightModel) : WeightState()

    /** 结果可用，但压深已过五分之三安全线，需提示。 */
    data class Degraded(val model: WeightModel, val reason: String) : WeightState()

    /** 纸厚非正，附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : WeightState()

    /** 压深非法（负数、到底压穿），拒收。 */
    data class Failed(val reason: String, val nowMs: Long) : WeightState()
}
