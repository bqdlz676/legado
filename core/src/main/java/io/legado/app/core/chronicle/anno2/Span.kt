package io.legado.app.core.chronicle.anno2

/**
 * 纪年区间（天文纪年口径）。
 *
 * 口径：
 * - 公元前记负整数，按天文纪年：公元 1 年前一年记为 0，再前一年记 -1，不另设「公元前 0 年」。
 * - 起止归一：构造后 [start] <= [end]；入参起 > 止时自动交换并置 [swapped] = true。
 * - 越界年份（|year| > [YEAR_LIMIT]）判 [invalid]，长度按 0 计，不抛异常。
 *
 * @param start 归一后下界（含）
 * @param end 归一后上界（含）
 * @param swapped 入参起 > 止、发生过交换即 true
 * @param invalid 任一端越界即 true；invalid 区间不参与跨度均值
 */
data class AnnoSpan(
    val start: Int,
    val end: Int,
    val swapped: Boolean,
    val invalid: Boolean,
) {
    /** 区间跨度（年）；invalid 记 0，避免下游除零或拿到负跨度。 */
    val length: Int get() = if (invalid) 0 else end - start

    companion object {
        /** 合法年份带宽；越界即 invalid，防止极端整数参与取模、排序与均值。 */
        const val YEAR_LIMIT: Int = 100_000

        /** 归一两点：起 > 止交换并标 [swapped]；任一端越界标 [invalid]。 */
        fun of(a: Int, b: Int): AnnoSpan {
            val invalid = a !in -YEAR_LIMIT..YEAR_LIMIT || b !in -YEAR_LIMIT..YEAR_LIMIT
            val lo = if (a <= b) a else b
            val hi = if (a <= b) b else a
            return AnnoSpan(start = lo, end = hi, swapped = a > b, invalid = invalid)
        }
    }
}
