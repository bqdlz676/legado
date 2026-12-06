package io.legado.app.core.battle.sim.force

/**
 * 单次交手结算结果 sealed 分支：正常结算 [Settled] / 输入非法 [Blocked]。
 * 为什么 sealed：出口两类互斥，上层 when 穷尽即可；非法输入走 [Blocked] 留理由，不抛异常。
 */
sealed class ForceFight {

    /**
     * 参战一方：不可变纯数据。
     *
     * @param sideId 阵营 / 单体标识；空白不进结算
     * @param sideName 可读名，仅用于结论回源，不参与数值计算
     * @param strength 开战兵力（人 / 队计）；必须 ≥ 0
     */
    data class ForceSide(
        val sideId: String,
        val sideName: String,
        val strength: Double,
    )

    /**
     * 交手结算结果：loss 为折损量，after 为钳零后剩余；lossRatio 为折损占开战兵力比例。
     *
     * @param attackerLoss 攻方折损（守方防御出力造成）
     * @param defenderLoss 守方折损（攻方攻击出力造成）
     * @param attackerAfter 攻方钳零后剩余
     * @param defenderAfter 守方钳零后剩余
     * @param attackerLossRatio 攻方折损占比；分母 0 时为 0
     * @param defenderLossRatio 守方折损占比；分母 0 时为 0
     */
    data class Settled(
        val attackerId: String,
        val defenderId: String,
        val attackerLoss: Double,
        val defenderLoss: Double,
        val attackerAfter: Double,
        val defenderAfter: Double,
        val attackerLossRatio: Double,
        val defenderLossRatio: Double,
        val notes: List<ForceNote>,
        val nowMs: Long,
    ) : ForceFight()

    /** 阻断：系数越界 / 兵力为负 / 标识空白；reason 为中文短句，不抛异常。 */
    data class Blocked(
        val reason: String,
        val notes: List<ForceNote>,
        val nowMs: Long,
    ) : ForceFight()
}
