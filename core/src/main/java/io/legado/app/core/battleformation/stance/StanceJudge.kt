package io.legado.app.core.battleformation.stance

import kotlin.math.abs

/**
 * 姿态相克研判器：查表得克制加成，钳上限，平手回中性（纯 JVM 纯函数）。
 *
 * 〔口径〕
 * - 加成取自 [StanceTable.edge]，本件再做一次双向钳制到 [-MAX_BONUS, MAX_BONUS]：
 *   表内条目是唯一规则来源，研判器不另造倍率，钳制只是防御性收口。
 * - 平手回中性：|advantage| 小于 [EPSILON] 判平手，[StanceRelation.resolved] 落
 *   [Stance.NEUTRAL]；非平手归占优一方（攻优归 ATTACK，守优归 DEFEND）。
 * - 浮点容差 [EPSILON]=1e-9：加成只做 ±上限与 0 的比较，容差用于挡掉 Double 运算的
 *   近零噪声，避免把 0.0 误判成微弱优势；非有限输入不进本研判器（表内不产 NaN/∞）。
 */
object StanceJudge {

    /** 平手判据容差；绝对值加成小于此值按 0 处理。 */
    const val EPSILON: Double = 1e-9

    /**
     * 研判一对姿态。
     *
     * @param attacker 攻方姿态。
     * @param defender 守方姿态。
     */
    fun match(attacker: Stance, defender: Stance): StanceRelation {
        val raw = StanceTable.edge(attacker, defender)
        val advantage = raw.coerceIn(-StanceTable.MAX_BONUS, StanceTable.MAX_BONUS)
        val countered = abs(advantage) > EPSILON
        val resolved = when {
            advantage > EPSILON -> Stance.ATTACK
            advantage < -EPSILON -> Stance.DEFEND
            else -> Stance.NEUTRAL
        }
        return StanceRelation(
            attacker = attacker,
            defender = defender,
            advantage = advantage,
            countered = countered,
            resolved = resolved,
        )
    }
}
