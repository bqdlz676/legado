package io.legado.app.core.host.orchisstep

/**
 * 兰纹·分级模型：把连续密度切成 N 级，声明边界、落级与封闭状态集合。
 *
 * 口径：密度必须非负且非 NaN；分级数必须落在 [2, 12]。
 * 等值归属规则：取值恰好等于某条非顶端边界时，归入上一级；顶端边界闭区间归入末级。
 * 本文件只声明形状，切级计算在 Host 内完成。
 */

/** 单一级别区间：lower 闭、upper 开（末级 upper 闭），count 为落入本级的样本数。 */
data class StepBand(
    val level: Int,
    val lower: Double,
    val upper: Double,
    val count: Int,
)

/** 分级结果快照。 */
data class StepModel(
    val levelCount: Int,
    val minDensity: Double,
    val maxDensity: Double,
    val bands: List<StepBand>,
    val assignments: List<Int>,
    val nowMs: Long,
)

/** 四态封闭集合：就绪 / 降级（密度全相等，只能落单级）/ 空态 / 失败。 */
sealed class StepState {

    /** 分级成立，各级边界与落级均已给出。 */
    data class Ready(val model: StepModel) : StepState()

    /** 结果可用，但密度全相等，退化为单级。 */
    data class Degraded(val model: StepModel, val reason: String) : StepState()

    /** 输入缺项（密度列表为空），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : StepState()

    /** 输入非法（NaN、负数、分级数越界），拒收并定位下标。 */
    data class Failed(val reason: String, val index: Int, val nowMs: Long) : StepState()
}
