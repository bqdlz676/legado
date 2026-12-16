package io.legado.app.contrast.sim

/**
 * 遭遇战结算（ENG-018）：兰彻斯特平方律简化 —— 有效战斗力平方之比定胜负与伤亡比例。
 * 有效战斗力 = 兵力 × 士气乘数 × 疲劳乘数；伏击方 ×2；守方在制高点 ×1.5。
 * 败方士气降一级（引擎随后按 ENG-019 处理 broken→解散，并令败方后撤 1 格）。
 */
object CombatResolver {

    data class CombatResult(
        val winner: ArmyState,
        val loser: ArmyState,
        val winnerLoss: Float,
        val loserLoss: Float,
        val log: String,
    )

    fun effective(a: ArmyState, grid: TerrainGrid, ambush: Boolean = false, defendingHighGround: Boolean = false): Float {
        var eff = a.strength * MoraleSystem.mult(a.morale) * MoraleSystem.combatMult(a.fatigue)
        if (ambush) eff *= 2f
        if (defendingHighGround) eff *= 1.5f
        return eff
    }

    fun resolve(
        attacker: ArmyState,
        defender: ArmyState,
        grid: TerrainGrid,
        ambushedByAttacker: Boolean = false,
    ): CombatResult {
        val defenderHigh = grid.highGround(defender.x, defender.y, 1)
        val ea = effective(attacker, grid, ambush = ambushedByAttacker)
        val eb = effective(defender, grid, defendingHighGround = defenderHigh)
        val aWins = ea >= eb
        val winner = if (aWins) attacker else defender
        val loser = if (aWins) defender else attacker
        val ew = if (aWins) ea else eb
        val el = if (aWins) eb else ea
        val w2 = ew * ew
        val l2 = el * el
        val total = (w2 + l2).coerceAtLeast(1e-4f)

        val loserLoss = (loser.strength * (w2 / total) * 1.6f).coerceIn(0.05f, loser.strength)
        val winnerLoss = (winner.strength * (l2 / total) * 0.4f).coerceAtMost(winner.strength)
        // 败方至少留 0.05 残兵（min 防区间反转）：直接归零会让 effective() 的比值变 0/0=NaN；
        // 是否全灭交给引擎按「strength ≤ 0.5」判定，战报数值始终可比。
        loser.strength = (loser.strength - loserLoss).coerceAtLeast(minOf(0.05f, loser.strength))
        winner.strength = (winner.strength - winnerLoss).coerceAtLeast(0f)
        loser.morale = MoraleSystem.lower(loser.morale)
        winner.fatigue = (winner.fatigue + 0.5f).coerceAtMost(MoraleSystem.FATIGUE_MAX)

        val tag = if (ambushedByAttacker) "（伏击 ×2）" else ""
        val highTag = if (defenderHigh) "（守方制高点 ×1.5）" else ""
        val log = "遭遇战$tag$highTag：${attacker.name}(${fmt(ea)}) vs ${defender.name}(${fmt(eb)}) → " +
            "${winner.name} 胜；${loser.name} 伤亡 ${fmt(loserLoss)}、士气降为 ${loser.morale}"
        return CombatResult(winner, loser, winnerLoss, loserLoss, log)
    }

    /** 败方后撤 1 格：在四邻里挑"离胜方更远且可通行"的格；无路可退则原地。 */
    fun retreatOneCell(loser: ArmyState, winner: ArmyState, grid: TerrainGrid): Boolean {
        if (loser.eliminated || loser.surrendered) return false
        val away = Math.abs(loser.x - winner.x) + Math.abs(loser.y - winner.y)
        var bestX = loser.x; var bestY = loser.y; var bestD = away
        for (d in DIRS) {
            val nx = loser.x + d.first; val ny = loser.y + d.second
            if (!grid.inBounds(nx, ny)) continue
            if (!grid.traversable(loser.x, loser.y, nx, ny, loser.type)) continue
            val dist = Math.abs(nx - winner.x) + Math.abs(ny - winner.y)
            if (dist > bestD) { bestD = dist; bestX = nx; bestY = ny }
        }
        val moved = bestX != loser.x || bestY != loser.y
        loser.x = bestX; loser.y = bestY
        return moved
    }

    private val DIRS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    private fun fmt(v: Float): String = ((v * 10).toInt() / 10f).toString()
}