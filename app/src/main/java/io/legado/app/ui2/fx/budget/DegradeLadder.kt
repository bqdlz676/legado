package io.legado.app.ui2.fx.budget

/**
 * 画质降级阶梯：固定四级，逐级减粒子、退辉光，最底层仍保留静态墨点残留。
 *
 * 每一级都必须有画面，不允许出现空白态：
 *  - [LEVEL_FULL]    ① 全粒子 + 辉光；
 *  - [LEVEL_HALF]    ② 减半粒子 + 辉光；
 *  - [LEVEL_QUARTER] ③ 四分之一粒子 + 去辉光；
 *  - [LEVEL_RESIDUE] ④ 静态墨点残留（无粒子运动，但纸面仍有墨渍落点）。
 *
 * 纯枚举映射，零 Compose 依赖，可单测收敛边界。
 */
object DegradeLadder {

    /** ① 全粒子 + 辉光。 */
    const val LEVEL_FULL = 0

    /** ② 减半粒子 + 辉光。 */
    const val LEVEL_HALF = 1

    /** ③ 四分之一粒子 + 去辉光。 */
    const val LEVEL_QUARTER = 2

    /** ④ 静态墨点残留。 */
    const val LEVEL_RESIDUE = 3

    /** 阶梯总级数。 */
    const val LEVEL_COUNT = 4

    /**
     * 按当前允许粒子数 [allowance] 与满档粒数 [full] 映射到阶梯级别。
     * 入参越界一律收敛：full ≤ 0 直接落第四级；allowance 夹到 0..full。
     */
    fun levelFor(allowance: Int, full: Int): Int {
        if (full <= 0) return LEVEL_RESIDUE
        val a = allowance.coerceIn(0, full)
        return when {
            a >= full -> LEVEL_FULL
            a >= full / 2 -> LEVEL_HALF
            a >= full / 4 -> LEVEL_QUARTER
            else -> LEVEL_RESIDUE
        }
    }

    /** 该级别是否保留辉光：仅前两级保留，后两级退掉辉光。 */
    fun hasGlow(level: Int): Boolean = level == LEVEL_FULL || level == LEVEL_HALF

    /**
     * 第四级残留墨点数量保底：至少 4 点，保证降级到底画面仍不空。
     */
    fun residueSpots(full: Int): Int = maxOf(4, full / 8)

    /** 级别越界收敛到合法区间 0..[LEVEL_RESIDUE]。 */
    fun clamp(level: Int): Int = level.coerceIn(LEVEL_FULL, LEVEL_RESIDUE)
}
