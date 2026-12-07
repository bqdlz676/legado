package io.legado.app.core.battleformation.stance

/**
 * 攻守姿态相克表（纯 JVM 纯查表，不持状态、不读时钟）。
 *
 * 相克环：守克攻（坚壁挫锐，攻方顿兵坚城）→ 攻克中性（主动击破观望之师）→
 * 中性克守（游走牵制，坚城无从发力）。三姿循环相克，同姿相遇为平手。
 *
 * 为什么加成设上限 [MAX_BONUS]：克制只是战力折算的一项修正，不允许单凭姿态相克
 * 把优劣拉满；上限集中在此常量，避免各调用点自造倍率。
 */
object StanceTable {

    /** 克制加成绝对值上限；表内 edge 只取 ± 此值或 0。 */
    const val MAX_BONUS: Double = 0.25

    /**
     * [a] 是否克制 [b]。
     *
     * 为什么用显式映射表而不是算术公式：相克关系是规则条目，显式列举便于复核与增补；
     * 公式编码（如模三）在新增姿态时容易算错且不可读。
     */
    fun counters(a: Stance, b: Stance): Boolean = COUNTER_MAP.any { (winner, loser) ->
        a == winner && b == loser
    }

    /**
     * 攻方相对守方的克制加成。
     *
     * @return +[MAX_BONUS] 攻方克制；-[MAX_BONUS] 守方反克；0.0 平手。
     */
    fun edge(attacker: Stance, defender: Stance): Double = when {
        counters(attacker, defender) -> MAX_BONUS
        counters(defender, attacker) -> -MAX_BONUS
        else -> 0.0
    }

    /** 相克环条目：胜者 → 负者。 */
    private val COUNTER_MAP: List<Pair<Stance, Stance>> = listOf(
        Stance.DEFEND to Stance.ATTACK,
        Stance.ATTACK to Stance.NEUTRAL,
        Stance.NEUTRAL to Stance.DEFEND,
    )
}
