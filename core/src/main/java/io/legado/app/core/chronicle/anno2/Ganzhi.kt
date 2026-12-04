package io.legado.app.core.chronicle.anno2

/**
 * 年干支（六十甲子）换算，纯算术：不读时钟、不联网、不引日期库、不读外部年表。
 *
 * 口径：锚点公元 4 年 = 甲子（序位 0）；序位 = euclidMod(year - 4, 60)，
 * 天干序 = 序位 mod 10，地支序 = 序位 mod 12。公元 0 年不在纪年体系内，
 * 入参为 0 或越界极端值判 invalid：[label] 返空串，不抛异常、不就近折位。
 *
 * @param year 入参公历年（负数为公元前，天文纪年口径）
 * @param index 甲子序位 0..59；invalid 不构造
 */
class YearGanzhi private constructor(val year: Int, val index: Int) {

    /** 干支两字（如「甲子」）；invalid 不构造，故非空。 */
    val label: String
        get() = "${STEMS[index % STEMS.size]}${BRANCHES[index % BRANCHES.size]}"

    companion object {
        /** 六十甲子周期；纪年、纪月、纪日同以此数循环。 */
        const val CYCLE: Int = 60

        /** 锚点公元年：公元 4 年甲子（与 chronicle/ganzhi 换算件同锚）。 */
        const val ANCHOR_YEAR: Int = 4

        /** 合法年份带宽；越界即 invalid。 */
        const val YEAR_LIMIT: Int = 100_000

        private val STEMS = charArrayOf('甲', '乙', '丙', '丁', '戊', '己', '庚', '辛', '壬', '癸')
        private val BRANCHES = charArrayOf('子', '丑', '寅', '卯', '辰', '巳', '午', '未', '申', '酉', '戌', '亥')

        /** 年 → 干支；year 为 0 或越界返 null（不构造非法干支）。 */
        fun of(year: Int): YearGanzhi? {
            if (year == 0 || year < -YEAR_LIMIT || year > YEAR_LIMIT) return null
            return YearGanzhi(year, euclidMod(year - ANCHOR_YEAR, CYCLE))
        }

        /** 年 → 干支两字串；invalid 返空串。 */
        fun label(year: Int): String = of(year)?.label ?: ""

        /** Euclidean 取模：结果恒落在 0..m-1，负年差不归一到负序位。 */
        private fun euclidMod(a: Int, m: Int): Int = ((a % m) + m) % m
    }
}
