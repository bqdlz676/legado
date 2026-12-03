package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import java.time.LocalDate

/**
 * 一日编年画像：干支日 / 年柱 / 节气 / 月相 / 纳音 / 旬空 / 建除 / 五行一次取完。
 *
 * 口径：任一缺失字段为 null，并在 [reasons] 登记中文原因；不出空白对象、不造占位干支。
 * 节气与朔望时刻同出一份 [CalendarTables]，不二次推算；日干支与 [GanzhiDayQuery.of] 同一数据源。
 */
data class DayProfile(
    /** 画像日期（入参原值带回）。 */
    val date: LocalDate,
    /** 日干支条目；表外 / 缺行为 null。 */
    val dayGanzhi: GanzhiDay?,
    /** 年柱条目；表外 / 缺行为 null。 */
    val yearGanzhi: GanzhiYear?,
    /** 最近节气 + 相差天数；无有效交节时刻为 null。 */
    val solarTerm: TermAt?,
    /** 月相结论；无朔可依时其内部字段为 null。 */
    val lunarPhase: LunarPhase?,
    /** 纳音五行名；干支未命中为 null。 */
    val nayin: String?,
    /** 旬空两支；干支未命中为 null。 */
    val xunkong: String?,
    /** 建除名；日支未命中为 null。 */
    val jianchu: String?,
    /** 天干五行；天干未命中为 null。 */
    val wuxing: String?,
    /** 缺失字段原因表：字段名 → 中文原因；命中字段不登记。 */
    val reasons: Map<String, String>,
)

/**
 * 历法门面：把日干支 / 年柱 / 节气 / 月相 / 术数五个查询器合成一个 [describe] 入口。
 *
 * 边界：本件只装配转发，查询口径全归各子查询器；表未装载时各字段落 null 并带原因，
 * 不抛异常、不静默补默认干支。供时间轴 / 观测台 / 实验台同一日期取同一套结论。
 */
class CalendarFacade(tables: CalendarTables) {

    private val dayQuery = GanzhiDayQuery.from(tables)
    private val yearQuery = GanzhiYearQuery.from(tables)
    private val termCalendar = SolarTermCalendar.from(tables)
    private val lunarPhase = LunarPhaseCalendar.from(tables)
    private val shushu = ShushuTable.from(tables)

    /**
     * 取一日全量编年画像：干支日 / 年柱 / 节气 / 月相 / 纳音 / 旬空 / 建除 / 五行。
     * 本函数纯：不读时钟、不抛异常、不联网；缺失字段在 [DayProfile.reasons] 留痕。
     */
    fun describe(date: LocalDate): DayProfile {
        val reasons = mutableMapOf<String, String>()

        // 日干支：与独立 [GanzhiDayQuery.of] 同调用、同数据源，保证画像与单查同值。
        val day = when (val result = dayQuery.of(date)) {
            is GanzhiDayResult.Resolved -> result.day
            is GanzhiDayResult.Missing -> {
                reasons["dayGanzhi"] = result.reason
                null
            }
        }

        // 年柱：按公历年查；公元前负年份由年表键直接命中。
        val year = when (val result = yearQuery.of(date.year)) {
            is GanzhiYearResult.Resolved -> result.entry
            is GanzhiYearResult.Missing -> {
                reasons["yearGanzhi"] = result.reason
                null
            }
        }

        // 节气：最近节气 + 相差天数；无有效交节时刻落 null 并留痕。
        val term = termCalendar.termAt(date)
            ?: run {
                reasons["solarTerm"] = "节气表无覆盖 $date 的有效交节时刻，不外推近似节气"
                null
            }

        // 月相：朔望时刻回源同一张表；无朔可依时内部字段为 null 并留痕。
        val phase = lunarPhase.phaseAt(date)
        if (phase.nearestNewMoon == null) {
            reasons["lunarPhase"] = "朔望表无覆盖 $date 的有效朔日，不外推月龄"
        }

        // 纳音：以日干支回表；日干支缺失或纳音未命中均落 null。
        val nayin = day?.ganzhi?.let { shushu.nayinOf(it) }
            ?: run {
                reasons["nayin"] = "日干支缺失或纳音表未命中，纳音无法归属"
                null
            }

        // 旬空：以日干支定旬首回表；未命中落 null。
        val xunkong = day?.ganzhi?.let { shushu.xunkongOf(it) }
            ?: run {
                reasons["xunkong"] = "日干支缺失或旬空表未命中，旬空无法归属"
                null
            }

        // 建除：以日支序位回表；日支缺失或未命中落 null。
        val jianchu = day?.branch?.let { shushu.jianchuOf(it) }
            ?: run {
                reasons["jianchu"] = "日支缺失或建除表未命中，建除无法归属"
                null
            }

        // 五行：取日天干五行；天干缺失或未命中落 null（地支五行另查 [ShushuTable.wuxingOf]）。
        val wuxing = day?.stem?.let { shushu.wuxingOf(it) }
            ?: run {
                reasons["wuxing"] = "天干缺失或五行表未命中，五行无法归属"
                null
            }

        return DayProfile(
            date = date,
            dayGanzhi = day,
            yearGanzhi = year,
            solarTerm = term,
            lunarPhase = phase,
            nayin = nayin,
            xunkong = xunkong,
            jianchu = jianchu,
            wuxing = wuxing,
            reasons = reasons,
        )
    }

    companion object {
        /** 注册表装配：五件契约齐备开出门面；任一缺件返回 null，由调用方走降级。 */
        fun fromRegistry(): CalendarFacade? =
            CalendarTables.fromRegistry()?.let { CalendarFacade(it) }
    }
}
