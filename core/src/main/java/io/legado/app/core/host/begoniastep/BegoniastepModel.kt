package io.legado.app.core.host.begoniastep

/**
 * 海棠纹压印·枝层模型：花数与枝距换算为每花层高、末花余高与减花建议。
 * 纯 JVM、纯整数；本包独立声明状态，不引用其他 host 包。
 */

/**
 * 枝层换算结果快照。
 *
 * @property flowerCount 花数（正整数）。
 * @property branchSpacing 枝距（整数毫米，枝列总高）。
 * @property diameter 对照花径（整数毫米），用于层高是否偏小的比较。
 * @property layerHeight 每花层高（枝距 / 花数，整数截断）。
 * @property remainder 末花余高（枝距 % 花数）。
 * @property reduceNeeded 是否需减花：层高小于花径。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class StepModel(
    val flowerCount: Int,
    val branchSpacing: Int,
    val diameter: Int,
    val layerHeight: Int,
    val remainder: Int,
    val reduceNeeded: Boolean,
    val nowMs: Long,
)

/**
 * 枝层四态：就绪 / 降级（花数过密）/ 空态（输入缺失）/ 失败（输入非法）。
 * 禁 null 兜底：每个分支都落在一个具体子型上。
 */
sealed class StepState {

    /** 分层成立，花数在合理区间。 */
    data class Ready(val model: StepModel) : StepState()

    /** 结果可用，但花数过密需提示排枝风险。 */
    data class Degraded(val model: StepModel, val reason: String) : StepState()

    /** 输入缺项（花数为 0、枝距或花径非正），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : StepState()

    /** 输入非法（负数、超上限），拒收。 */
    data class Failed(val reason: String, val nowMs: Long) : StepState()
}
