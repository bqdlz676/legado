package io.legado.app.core.pagefold.springsettle

import kotlin.math.abs

/**
 * 判停规则：位移容差、速度容差、收敛步数上限。
 *
 * @property dispTol 位移容差：|x| 不大于此值视为位移入阈
 * @property velTol 速度容差：|v| 不大于此值视为速度入阈
 * @property maxSteps 最长收敛步数：超过即兜底判停，防长尾不收口
 *
 * 〔为什么需要本件〕弹簧收敛没有绝对静止时刻，只能按双阈值判到位；步数上限兜底，
 * 防止极端参数下折面永远不收口。与 core.pageflip.settle.ArrivalRule 同概念不同 FQN。
 *
 * 〔规则〕
 * - 容差非正、步数上限非正、或容差非有限：[valid]=false，判 [Verdict.INVALID]。
 * - 相位非有限或步数为负：判 [Verdict.INVALID]（坏输入不参与到位结论）。
 * - |x|≤位移容差 且 |v|≤速度容差：[Verdict.RESTED]。
 * - 未入阈但步数已达上限：[Verdict.CAPPED]。
 * - 其余：[Verdict.ACTIVE]。
 */
data class RestRule(
    val dispTol: Double,
    val velTol: Double,
    val maxSteps: Int,
) {

    /** 判停结论。 */
    enum class Verdict {
        RESTED,
        ACTIVE,
        CAPPED,
        INVALID,
    }

    /** 规则参数是否成立。 */
    val valid: Boolean
        get() = dispTol.isFinite() && velTol.isFinite() && maxSteps > 0 &&
            dispTol > 0.0 && velTol > 0.0

    /**
     * 判一帧相位是否到位。
     *
     * @param phase 当前相位
     * @param steps 已推进步数
     */
    fun verdict(phase: SpringPhase, steps: Int): Verdict {
        if (!valid || !phase.isFinite() || steps < 0) return Verdict.INVALID
        if (abs(phase.x) <= dispTol && abs(phase.v) <= velTol) return Verdict.RESTED
        if (steps >= maxSteps) return Verdict.CAPPED
        return Verdict.ACTIVE
    }

    companion object {
        /** 默认规则：位移 / 速度双千分位入阈，最长 240 步兜底。 */
        val DEFAULT: RestRule = RestRule(dispTol = 0.001, velTol = 0.001, maxSteps = 240)
    }
}
