package io.legado.app.core.pageflip.settle

import kotlin.math.sqrt

/**
 * 阻尼规格：刚度 k、阻尼 c、质量 m，派生阻尼比 ζ 与阻尼态。
 *
 * 〔为什么需要本件〕翻页回弹是否过冲、沉坠多快，由阻尼比决定；参数收口与态判定
 * 集中在本件，收敛判据只消费阻尼态，不重复算 ζ。
 *
 * 〔规则〕
 * - 刚度 / 质量非正、或任一参数非有限：[valid]=false，阻尼比收敛 NaN。
 * - 阻尼为负：物理上非耗散，阻尼比钳到 0（不把负 ζ 带进态判定）。
 * - 阻尼比超过 [MAX_RATIO] 按上限钳回（过阻尼拖尾过长时，分类只关心 >1）。
 */
data class SettleDamping(
    val stiffness: Double,
    val damping: Double,
    val mass: Double,
) {

    /** 阻尼态：欠阻尼带回弹 / 临界直落 / 过阻尼慢沉 / 非法参数。 */
    enum class State {
        UNDERDAMPED,
        CRITICAL,
        OVERDAMPED,
        INVALID,
    }

    /** 参数是否成立：刚度质量为正且全部有限。 */
    val valid: Boolean = stiffness.isFinite() && mass.isFinite() &&
        damping.isFinite() && stiffness > 0.0 && mass > 0.0

    /** 阻尼比 ζ = c / (2√(km))；非法参数为 NaN，负阻尼钳 0，超上限钳回。 */
    val dampingRatio: Double = when {
        !valid -> Double.NaN
        else -> {
            val natural = 2.0 * sqrt(stiffness * mass)
            val raw = damping / natural
            raw.coerceIn(0.0, MAX_RATIO)
        }
    }

    /** 阻尼态：按 ζ 三态分流；非法参数落 [State.INVALID]。 */
    val state: State = when {
        !valid -> State.INVALID
        dampingRatio < 1.0 - CRITICAL_EPS -> State.UNDERDAMPED
        dampingRatio > 1.0 + CRITICAL_EPS -> State.OVERDAMPED
        else -> State.CRITICAL
    }

    companion object {
        /** 阻尼比上限：再大的过阻尼分类结论相同，钳回防数值发散。 */
        const val MAX_RATIO: Double = 10.0

        /** 临界容差：ζ 在 1±该容差内视为临界阻尼。 */
        const val CRITICAL_EPS: Double = 1e-9
    }
}
