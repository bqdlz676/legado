package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * 节气条目回传：公历年 + 节气名 + 交节时刻 + 太阳黄经附记。
 *
 * 口径回源：`calendar/solar_terms.tsv`（year / term / datetime_local / lon_sun），
 * 时刻为 UTC+8 到分；本件只查表，不按黄经均分排缺节气、不二次推算交节时刻。
 */
data class SolarTermRef(
    /** 节气归属公历年（交节时刻所在年）。 */
    val year: Int,
    /** 节气名（如「冬至」「立春」）。 */
    val name: String,
    /** 交节时刻（本地，UTC+8）；表内时刻缺失为 null。 */
    val dateTime: LocalDateTime?,
    /** 太阳视黄经（度，两位小数）；附记可空。 */
    val sunLon: Double?,
)

/**
 * 最近节气结论：节气条目 + 距给定日期的日数差。
 *
 * [daysDiff] 口径：`给定日期 − 节气日`；正值表示节气已过、负值表示节气尚未来；
 * 按自然日取整，不按时刻小时折零头。
 */
data class TermAt(
    /** 最近节气条目。 */
    val term: SolarTermRef,
    /** 距给定日期的日数差（口径见类 KDoc）。 */
    val daysDiff: Int,
)

/**
 * 节气日历查询器：绑定一份 [CalendarTables]，跨年份查表。
 *
 * 边界：节气表实测覆盖 1900 … 2100；跨年边界（12 月下旬到次年 1 月）由全时刻升序索引
 * 自动跨表，不在本件内按公历年截断。表外日期最近节气返回 null，不补近似节气。
 */
class SolarTermCalendar(private val tables: CalendarTables) {

    /** 某年全部节气：按交节时刻升序；无记录返空表（不造占位节气）。 */
    fun termsOf(year: Int): List<SolarTermRef> = tables.solarTermsOf(year)
        .map { SolarTermRef(it.year, it.name, it.dateTime, it.sunLon) }

    /**
     * 最近节气：跨全部年份按日距取最近，带回相差天数；无有效交节时刻返回 null。
     * 同距取交节较早者（口径同 [CalendarTables.termNearest]）。
     */
    fun termAt(date: LocalDate): TermAt? {
        val nearest = tables.termNearest(date) ?: return null
        val termDate = nearest.dateTime?.toLocalDate() ?: return null
        val diff = ChronoUnit.DAYS.between(termDate, date)
        return TermAt(
            term = SolarTermRef(nearest.year, nearest.name, nearest.dateTime, nearest.sunLon),
            daysDiff = diff.toInt(),
        )
    }

    /**
     * 下一节气：交节时刻晚于给定日 00:00 的第一条，按时刻升序；跨年自动落入次年表。
     * 表内无更晚节气（如晚于 2100 冬至）返回 null，不外推次年节气。
     */
    fun nextTerm(date: LocalDate): SolarTermRef? = tables.termAfter(date)
        ?.let { SolarTermRef(it.year, it.name, it.dateTime, it.sunLon) }

    companion object {
        /** 装配口径：测试 / 生产注入同一份表，查询口径不分叉。 */
        fun from(tables: CalendarTables): SolarTermCalendar = SolarTermCalendar(tables)
    }
}
