package io.legado.app.core.host.lintelstep

/**
 * 楣·材分八等模型：把斗栱用材需求值归入法式八等材，给出每等断面广厚与落级结果。
 *
 * 口径：需求值必须非负且非 NaN；八等材表写死在 Host，等级数字越小材越大
 * （一等材广九寸厚六寸，八等材广四寸五分厚三寸）。
 * 等值归属规则：取值恰好等于某条非顶端边界时归入上一级；顶端最大值闭入末级。
 * 本文件只声明形状，分级计算在 Host 内完成。
 */

/**
 * 单一材等区间：band 为落级序号 0（需求最低，八等材）至 7（需求最高，一等材）。
 *
 * @property band 落级序号，与表内等级互逆：level = 8 - band。
 * @property level 法式材等 1..8。
 * @property width 该等材广（寸）。
 * @property depth 该等材厚（寸）。
 * @property lower 需求值下界（闭）。
 * @property upper 需求值上界（开，末级闭）。
 * @property count 落入该等的构件条数。
 */
data class StepGrade(
    val band: Int,
    val level: Int,
    val width: Double,
    val depth: Double,
    val lower: Double,
    val upper: Double,
    val count: Int,
)

/**
 * 分级结果快照。
 *
 * @property requirements 原始需求值序列，原样保留便于回溯。
 * @property minReq 需求最小值。
 * @property maxReq 需求最大值。
 * @property grades 八等材区间与各等落条数。
 * @property assignments 逐条落级序号（0..7），与 requirements 同序。
 * @property nowMs 调用方注入的时间戳。
 */
data class StepModel(
    val requirements: List<Double>,
    val minReq: Double,
    val maxReq: Double,
    val grades: List<StepGrade>,
    val assignments: List<Int>,
    val nowMs: Long,
)

/** 四态封闭集合：就绪 / 降级（需求全相等，只能落单级）/ 空态 / 失败。 */
sealed class StepState {

    /** 分级成立，八等断面与落级均已给出。 */
    data class Ready(val model: StepModel) : StepState()

    /** 结果可用，但需求全相等，退化为单级落条。 */
    data class Degraded(val model: StepModel, val reason: String) : StepState()

    /** 输入缺项（需求列表为空），附文案建议。 */
    data class Empty(val reason: String, val suggestion: String, val nowMs: Long) : StepState()

    /** 输入非法（NaN、负数），拒收并定位下标。 */
    data class Failed(val reason: String, val index: Int, val nowMs: Long) : StepState()
}
