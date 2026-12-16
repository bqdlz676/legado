package io.legado.app.contrast.sim

/**
 * 士气 / 疲劳 / 补给（ENG-019）：四档士气 + 疲劳 0..5 + 断粮加速。
 * 口径：疲劳 = 当天行军距离 / 日行上限 + 已有疲劳；疲劳 > 4 → 士气降一级；士气 broken → 军队解散（消失）。
 * 补给断绝 > 3 回合 → 疲劳加速（每回合额外 +1）。
 */
object MoraleSystem {
    val ORDER = listOf("high", "steady", "wavering", "broken")
    const val DAY_LIMIT = 8.0
    const val FATIGUE_MAX = 5.0f

    fun rank(m: String): Int = ORDER.indexOf(m).let { if (it < 0) 1 else it }

    /** 降一级，已到 broken 不再降（不越界）。 */
    fun lower(m: String): String = ORDER.getOrElse(rank(m) + 1) { "broken" }

    /** 升一级，已到 high 不再升。事件"士气回升"用。 */
    fun raise(m: String): String = ORDER.getOrElse(rank(m) - 1) { "high" }

    /** 士气对战斗力的乘数（high 1.2 → broken 0.45）。 */
    fun mult(m: String): Float = when (m) {
        "high" -> 1.2f
        "steady" -> 1.0f
        "wavering" -> 0.8f
        "broken" -> 0.45f
        else -> 1.0f
    }

    /** 疲劳对行军速度的乘数（每点 -10%，地板 40%）。 */
    fun speedMult(fatigue: Float): Float = (1f - fatigue * 0.1f).coerceAtLeast(0.4f)

    /** 疲劳对战斗力的乘数（每点 -8%，地板 60%）。 */
    fun combatMult(fatigue: Float): Float = (1f - fatigue * 0.08f).coerceAtLeast(0.6f)

    /**
     * 行军后的状态更新：返回新疲劳值；若已解散（morale == broken）由调用方置 eliminated。
     * 断粮加速：supplyCutTurns > 3 时，额外疲劳 +1。
     */
    fun afterMovement(a: ArmyState, movedCells: Int): Float {
        val base = movedCells / DAY_LIMIT
        val extra = if (a.supplyCutTurns > 3) 1.0f else 0f
        val next = (a.fatigue + base.toFloat() + extra).coerceAtMost(FATIGUE_MAX)
        a.fatigue = next
        if (next > 4f && a.morale != "broken") {
            a.morale = lower(a.morale)
        }
        return next
    }
}