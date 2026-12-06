package io.legado.app.core.pageflip.settle

import kotlin.math.abs

/**
 * 到位判据：位移容差、速度容差、收敛步数上限。
 *
 * 〔为什么需要本件〕弹簧收敛没有绝对静止时刻，只能按双阈值判到位；步数上限兜底，
 * 防止极端参数下动画永远不收口。
 *
 * 〔规则〕
 * - 位移 / 速度容差非正、步数上限非正、或容差非有限：[valid]=false，判 [Verdict.INVALID]。
 * - 相位非有限或步数为负：判 [Verdict.INVALID]（坏输入不参与到位结论）。
 * - |x|≤位移容差 且 |v|≤速度容差：[Verdict.RESTED]。
 * - 未入阈但步数已达上限：[Verdict.CAPPED]（超限情形由 [SettleTrace] 按已到位留痕）。
 * - 其余：[Verdict.ACTIVE]。
 */
data class ArrivalRule(
    val dispTol: Double,
    val velTol: Double,
    val maxSteps: Int,
) {

    /** 到位结论。 */
    enum class Verdict {
        RESTED,
        ACTIVE,
        CAPPED,
        INVALID,
    }

    /** 规则参数是否成立：双容差为正、上限为正且全部有限。 */
    val valid: Boolean = dispTol.isFinite() && velTol.isFinite() &&
        dispTol > 0.0 && velTol > 0.0 && maxSteps > 0

    fun verdict(phase: SettlePhase, steps: Int): Verdict {
        if (!valid) return Verdict.INVALID
        if (!phase.isFinite() || steps < 0) return Verdict.INVALID
        if (abs(phase.x) <= dispTol && abs(phase.v) <= velTol) return Verdict.RESTED
        if (steps >= maxSteps) return Verdict.CAPPED
        return Verdict.ACTIVE
    }

    companion object {
        /** 默认容差与步数上限：页内翻页回弹的常规收口口径。 */
        val DEFAULT: ArrivalRule = ArrivalRule(dispTol = 0.01, velTol = 0.05, maxSteps = 120)
    }
}
