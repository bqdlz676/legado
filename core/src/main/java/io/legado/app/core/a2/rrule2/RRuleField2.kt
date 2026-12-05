package io.legado.app.core.a2.rrule2

import java.time.LocalDate

/**
 * 重复规则辅助件：频次别名映射、周别名映射、月天数与周序号口径集中在此，
 * 展开内核只做步进与排除收口。
 *
 * 为什么单拆：别名表与日历边界（闰二月、月长度）在解析与展开两处都会用到；
 * 口径散点容易一处按 0=周一、一处按 0=周日，故收口为纯函数。
 */
internal object RRuleField2 {

    /** 周别名 → 周序号（0=周日，1=周一 … 6=周六），与 cron2 口径对齐。 */
    private val DAY_NAMES: Map<String, Int> = mapOf(
        "SU" to 0, "MO" to 1, "TU" to 2, "WE" to 3, "TH" to 4, "FR" to 5, "SA" to 6,
    )

    /** 频次文本 → 枚举；未知频次回 null。 */
    fun parseFreq(token: String): Freq2? = when (token.uppercase()) {
        "DAILY" -> Freq2.DAILY
        "WEEKLY" -> Freq2.WEEKLY
        "MONTHLY" -> Freq2.MONTHLY
        "YEARLY" -> Freq2.YEARLY
        else -> null
    }

    /** 周别名逗号串 → 周序号集合；任一别名不可解析回 null。 */
    fun parseByDay(token: String): Set<Int>? {
        val out = LinkedHashSet<Int>()
        for (part in token.split(",")) {
            val name = part.trim().uppercase()
            out.add(DAY_NAMES[name] ?: return null)
        }
        return out
    }

    /** 当月天数：格里历四百年一闰、百年不闰。 */
    fun daysInMonth(year: Int, month: Int): Int {
        val leap = year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)
        return when (month) {
            2 -> if (leap) 29 else 28
            1, 3, 5, 7, 8, 10, 12 -> 31
            else -> 30
        }
    }

    /** 纪元秒 → 周序号（0=周日）；口径为 UTC 民用日历。 */
    fun dowOfEpoch(epochSecond: Long): Int {
        val date = LocalDate.ofEpochDay(Math.floorDiv(epochSecond, 86400L))
        return date.dayOfWeek.value % 7
    }
}
