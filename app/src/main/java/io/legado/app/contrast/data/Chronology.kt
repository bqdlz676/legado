package io.legado.app.contrast.data

/**
 * 干支换算（GL-019：纪年换算 ≤ 8ms；纯算术，O(1)）。
 * 口径：公元 4 年 = 甲子年；公元前 n 年对应天文年 1−n（与主仓 calendar/ganzhi_years.tsv 同口径，
 * 该表把前 722 年记在 -721 行 → 己未，单测已钉住）。
 */
object Chronology {

    private const val STEMS = "甲乙丙丁戊己庚辛壬癸"
    private const val BRANCHES = "子丑寅卯辰巳午未申酉戌亥"
    private val ZODIAC = listOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")

    /** 六十甲子序号 0..59。 */
    fun cycleIndex(year: Int, bce: Boolean): Int {
        val astro = if (bce) 1 - year else year
        return ((astro - 4) % 60 + 60) % 60
    }

    fun ganzhiOf(year: Int, bce: Boolean): String {
        val idx = cycleIndex(year, bce)
        return "${STEMS[idx % 10]}${BRANCHES[idx % 12]}"
    }

    fun zodiacOf(year: Int, bce: Boolean): String = ZODIAC[cycleIndex(year, bce) % 12]

    /** 公元年份的便捷入口（负值按公元前解释）。 */
    fun ganzhiOfSigned(year: Int): String =
        if (year < 0) ganzhiOf(-year, true) else ganzhiOf(year, false)
}