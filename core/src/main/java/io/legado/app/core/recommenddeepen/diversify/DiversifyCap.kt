package io.legado.app.core.recommenddeepen.diversify

/**
 * 多样性连续段约束：同一分类在结果中最多连续出现 [maxConsecutive] 个。
 *
 * 为什么下限为 1：上限 0 意味着任何分类都不能落位，重排必然全空，不是可执行约束；
 * 构造期拒绝 <1 的值，避免上层把「不做多样性」误写成 0。
 *
 * @param maxConsecutive 同类连续个数上限；≥1。
 */
data class DiversifyCap(
    val maxConsecutive: Int,
) {
    init {
        require(maxConsecutive >= 1) { "DiversifyCap.maxConsecutive 须 ≥1: $maxConsecutive" }
    }
}

/**
 * 约束执行档位：严格档守连续上限；放宽档在选不满时解除上限兜底，保证候选不丢。
 *
 * 为什么保留两档而不是静默放宽：上层需要区分「守约束排出来的序」与「兜底放宽
 * 排出来的序」，回放与 A/B 对照时按档位核对，避免放宽结果被当成严格结果。
 */
enum class RelaxLevel {

    /** 严格档：同类连续达到上限后，同类候选让位到后续轮次。 */
    STRICT,

    /** 放宽档：严格档选不满（剩余候选全部撞上限）时解除上限，保证候选全量落位。 */
    RELAXED,
}
