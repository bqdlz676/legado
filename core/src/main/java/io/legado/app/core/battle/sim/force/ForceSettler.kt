package io.legado.app.core.battle.sim.force

/**
 * 兵力结算器（纯函数：不读时钟、不随机、不碰平台类型）。
 *
 * 口径：守方折损 = 攻方开战兵力 × 攻击系数；攻方折损 = 守方开战兵力 × 防御系数；
 * 双方剩余兵力钳零；折损占比在分母 0 时返 0。系数只缩放对方出力，不重复扣减己方。
 */
object ForceSettler {

    /**
     * 结算一次攻守交手。
     *
     * @param attacker 攻方；@param defender 守方
     * @param attackCoef 攻击系数（守方折损比例），默认 [ForceRules.DEFAULT_ATTACK_COEF]
     * @param defenseCoef 防御系数（攻方折损比例），默认 [ForceRules.DEFAULT_DEFENSE_COEF]
     * @param nowMs 时间戳入参：本件不读系统时钟，留痕时刻由上层携带
     */
    fun settle(
        attacker: ForceFight.ForceSide,
        defender: ForceFight.ForceSide,
        attackCoef: Double = ForceRules.DEFAULT_ATTACK_COEF,
        defenseCoef: Double = ForceRules.DEFAULT_DEFENSE_COEF,
        nowMs: Long,
    ): ForceFight {
        val notes = mutableListOf<ForceNote>()

        // 闸门一：标识空白先拒绝，不拿无名队伍入账。
        if (attacker.sideId.isBlank() || defender.sideId.isBlank()) {
            return ForceFight.Blocked("参战方标识为空白，交手无法归属", notes, nowMs)
        }
        // 闸门二：初始兵力为负属录入异常；为什么不钳零后继续——坏数据应阻断而非被悄悄修正。
        if (!ForceRules.isValidStrength(attacker.strength) ||
            !ForceRules.isValidStrength(defender.strength)
        ) {
            notes += ForceNote.NegativeStrength
            return ForceFight.Blocked("参战方初始兵力为负，数据异常", notes, nowMs)
        }
        // 闸门三：系数越界拒绝；大于 1 会把折损算成增兵方向相反，必须拦在结算前。
        if (!ForceRules.isValidCoef(attackCoef) || !ForceRules.isValidCoef(defenseCoef)) {
            notes += ForceNote.InvalidCoefficient
            return ForceFight.Blocked(
                "伤亡系数越界（攻击 $attackCoef / 防御 $defenseCoef），数据异常",
                notes,
                nowMs,
            )
        }

        // 伤亡按各自系数：攻方出力打伤守方，守方据险打伤攻方；折损不超过本方在册兵力，
        // 空编制一方无兵可折损，折损落 0（与剩余兵力钳零口径一致）。
        val defenderLoss = minOf(attacker.strength * attackCoef, defender.strength)
        val attackerLoss = minOf(defender.strength * defenseCoef, attacker.strength)
        notes += ForceNote.DefenseCasualtyApplied
        notes += ForceNote.AttackCasualtyApplied

        // 钳零：原始差值为负（折损超出在册兵力，确实需要钳到 0）才记钳零痕；恰扣到零属触底未越界，不凑留痕。
        val attackerRaw = attacker.strength - attackerLoss
        val defenderRaw = defender.strength - defenderLoss
        val attackerAfter = ForceRules.clampNonNegative(attackerRaw)
        val defenderAfter = ForceRules.clampNonNegative(defenderRaw)
        if (attackerRaw < 0.0 || defenderRaw < 0.0) notes += ForceNote.ForceClampedToZero

        // 安全比例：分母为 0（空编制）时返 0，并留痕说明兜底口径。
        val attackerRatio = ForceRules.safeRatio(attackerLoss, attacker.strength)
        val defenderRatio = ForceRules.safeRatio(defenderLoss, defender.strength)
        if (attacker.strength <= 0.0 || defender.strength <= 0.0) {
            notes += ForceNote.ZeroDenominatorRatio
        }

        return ForceFight.Settled(
            attackerId = attacker.sideId,
            defenderId = defender.sideId,
            attackerLoss = attackerLoss,
            defenderLoss = defenderLoss,
            attackerAfter = attackerAfter,
            defenderAfter = defenderAfter,
            attackerLossRatio = attackerRatio,
            defenderLossRatio = defenderRatio,
            notes = notes,
            nowMs = nowMs,
        )
    }
}
