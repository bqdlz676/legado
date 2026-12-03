package io.legado.app.core.text.layout.timeline

/**
 * 纪年锚：公元年并排年号序年与干支，纯值对象，不查表、不换算。
 *
 * 〔越界口径〕year 落在 [MIN_YEAR, MAX_YEAR] 之外判 [invalid]，只打标记不抛；
 * 坏纪年不该拖垮归格分页链路，上层按无效锚兜底显示。
 * 〔排序口径〕[sortKey] 一律取公元年；越界年保留原 year 值参与稳定排序，
 * 不钳改界内——钳改会抹掉原始锚点，复盘无法回源。
 *
 * @property year 公元年（负数为公元前）。
 * @property eraName 年号名（如「建安」）；无年号为空串。
 * @property eraYear 年号序年（元年 = 1）；无年号为 0。
 * @property ganzhi 干支（如「辛酉」）；无干支为空串。
 */
data class EraYear(
    val year: Int,
    val eraName: String,
    val eraYear: Int,
    val ganzhi: String,
) {

    /** 公元年越下界或上界即无效；界内含端点。 */
    val invalid: Boolean get() = year < MIN_YEAR || year > MAX_YEAR

    /** 归格与排序的统一键：公元年；无效年也按原 year 比，不另造键。 */
    val sortKey: Int get() = year

    /**
     * 同年判定：公元年相等即同年。
     * 改元当年年号不同但公元年重合，仍归一格——年表对照以公元年为轴。
     */
    fun isSameYearAs(other: EraYear): Boolean = year == other.year

    companion object {
        const val MIN_YEAR = -3000
        const val MAX_YEAR = 3000

        /** 缺年空档格 / 省略格用的占位锚：干支与年号序年留空，year 由调用方注入。 */
        fun placeholder(year: Int, label: String = ""): EraYear =
            EraYear(year = year, eraName = label, eraYear = 0, ganzhi = "")
    }
}
