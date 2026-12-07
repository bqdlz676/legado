package io.legado.app.core.host.fontrule

/**
 * 行距规则域模型（纯 JVM 整数）。
 * 倍数走 x100 口径：150 表示 1.50 倍；字号走 x10 口径：180 表示 18sp。
 * 本包收口推荐倍数、实际行高像素与越界降级，不触平台度量。
 */

/** 宿主四态：Ready 常规；Degraded 出现过越界；Empty 尚未拿到规则；Failed 不变量被破坏。 */
enum class FontruleStage { Ready, Degraded, Empty, Failed }

/** 最近一次事件处置标记。 */
enum class FontruleMark { PLAIN, RECOMMENDED, INVALID, FALLBACK, REJECTED }

/**
 * 行距规则常量与推算单一源。
 * [MIN_RATIO_X100]/[MAX_RATIO_X100] 倍数合法区间；[DEFAULT_RATIO_X100] 回落倍数。
 */
object FontruleSpec {
    const val MIN_SIZE_X10: Int = 100
    const val MAX_SIZE_X10: Int = 320
    const val DEFAULT_SIZE_X10: Int = 180
    const val MIN_RATIO_X100: Int = 100
    const val MAX_RATIO_X100: Int = 240
    const val DEFAULT_RATIO_X100: Int = 170
    const val RATIO_FLOOR: Int = 120
    const val RATIO_CEIL: Int = 220

    /** 字号是否落在合法区间。 */
    fun sizeInRange(sizeX10: Int): Boolean = sizeX10 in MIN_SIZE_X10..MAX_SIZE_X10

    /** 倍数是否落在合法区间。 */
    fun ratioInRange(ratioX100: Int): Boolean = ratioX100 in MIN_RATIO_X100..MAX_RATIO_X100

    /**
     * 按字号推荐行距倍数（x100）：18sp 基准 1.70；字号每降 2sp 松 0.05，
     * 每升 2sp 紧 0.05；推荐值再收在 [RATIO_FLOOR, RATIO_CEIL]。
     */
    fun recommendRatio(sizeX10: Int): Int {
        val steps = (sizeX10 - DEFAULT_SIZE_X10) / 20
        val raw = DEFAULT_RATIO_X100 - steps * 5
        return when {
            raw < RATIO_FLOOR -> RATIO_FLOOR
            raw > RATIO_CEIL -> RATIO_CEIL
            else -> raw
        }
    }

    /** 实际行高像素：字号 sp * 倍数 / 100，整数截断。 */
    fun lineHeightPx(sizeX10: Int, ratioX100: Int): Int {
        val sizeSp = sizeX10 / 10
        return sizeSp * ratioX100 / 100
    }
}

/**
 * 行距快照（不可变，外部只读）。
 * @property sizeX10 当前字号 x10。
 * @property ratioX100 当前行距倍数 x100。
 * @property lineHeightPx 折算后的实际行高像素。
 * @property recommendedRatioX100 按当前字号推算的推荐倍数。
 */
data class FontruleState(
    val sizeX10: Int,
    val ratioX100: Int,
    val lineHeightPx: Int,
    val recommendedRatioX100: Int,
)

/** 事件封闭集合：迁移规则收口在 [FontruleHost]。 */
sealed interface FontruleEvent {
    /** 下发字号与倍数；越界降级并回落推荐值。 */
    data class SetRule(val sizeX10: Int, val ratioX100: Int) : FontruleEvent

    /** 只按字号求推荐倍数并落位。 */
    data class Recommend(val sizeX10: Int) : FontruleEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : FontruleEvent
}
