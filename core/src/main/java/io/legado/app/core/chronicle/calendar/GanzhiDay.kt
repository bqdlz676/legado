package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import java.time.LocalDate

/**
 * 日干支解得条目：天干 + 地支 + 六十甲子序位（1–60）。
 *
 * 口径回源：`calendar/ganzhi_days.tsv`（date / ganzhi_day / weekday / julian_day）逐日查表；
 * 序位回源 `calendar/shushu_tables.tsv` 的 `liushi_jiazi` 分类（甲子=1 … 癸亥=60）。
 * 本件只查表、不按六十周期反推越界日期；缺行 / 越界落 [GanzhiDayResult.Missing]。
 */
data class GanzhiDay(
    /** 查表日期（入参原值带回，便于回源定位）。 */
    val date: LocalDate,
    /** 天干单字（如「甲」）。 */
    val stem: String,
    /** 地支单字（如「子」）。 */
    val branch: String,
    /** 干支串（天干 + 地支，如「甲子」）。 */
    val ganzhi: String,
    /** 六十甲子序位 1–60；与 [ganzhi] 一一对应。 */
    val ordinal: Int,
)

/**
 * 日干支查询结论封闭集：命中 / 缺表覆盖，互斥，禁 null 兜底。
 * [Missing] 带回中文原因，不就近猜测、不按周期外推。
 */
sealed interface GanzhiDayResult {

    /** 命中：[day] 为完整日干支条目。 */
    data class Resolved(val day: GanzhiDay) : GanzhiDayResult

    /** 缺表覆盖：表未装载 / 日期越界 / 表内缺行 / 序位缺失；[reason] 带回具体原因。 */
    data class Missing(val reason: String) : GanzhiDayResult
}

/**
 * 日干支查询器：绑定一份 [CalendarTables]，纯查表无推算。
 *
 * 边界：日表实测覆盖 1900-01-01 … 2100-12-31；早于首日 / 晚于末日落 [GanzhiDayResult.Missing]，
 * 原因写明「超出表覆盖」。2100 之后 ΔT 不确定度增大，本层不外推；公元前日干支亦不在日表覆盖内。
 */
class GanzhiDayQuery(private val tables: CalendarTables) {

    /**
     * 查某日干支：表内命中返回 [GanzhiDayResult.Resolved]；越界 / 缺行返回 [GanzhiDayResult.Missing]。
     * 本函数纯：不读时钟、不抛异常、不做网络读取。
     */
    fun of(date: LocalDate): GanzhiDayResult {
        // 闸门①：日表未装载。无表可查时不按周期反推，显式落缺失。
        val bounds = tables.dayBounds()
            ?: return GanzhiDayResult.Missing("日干支表未装载，无表可查，不按六十周期反推")

        // 闸门②：越界判定。区间取自表内首末日，不写死常量，扩表后口径自动跟随。
        if (date < bounds.first || date > bounds.second) {
            return GanzhiDayResult.Missing(
                "超出表覆盖：$date 不在 ${bounds.first}…${bounds.second} 区间内",
            )
        }

        // 闸门③：表内缺行。日表按日唯一，缺行即数据缺口，不外推补值。
        val ganzhi = tables.ganzhiOf(date)
            ?: return GanzhiDayResult.Missing("表内缺 $date 的日干支行，不外推补值")

        // 闸门④：序位归属。六十甲子表缺该干支行时，序位无法归属，不臆断 1–60 位次。
        val ordinal = tables.shushuOf(ganzhi)?.value?.toIntOrNull()
            ?: return GanzhiDayResult.Missing("六十甲子表缺「$ganzhi」序位，序位无法归属")
        if (ordinal !in 1..60) {
            return GanzhiDayResult.Missing("「$ganzhi」序位 $ordinal 不在 1–60 甲子周期内")
        }

        // 干支串固定两字：长度非法属脏数据，落缺失不抛越界异常；首字天干、次字地支。
        if (ganzhi.length != 2) {
            return GanzhiDayResult.Missing("日干支行「$ganzhi」长度不为 2，干支无法归属")
        }
        val stem = ganzhi.substring(0, 1)
        val branch = ganzhi.substring(1, 2)
        return GanzhiDayResult.Resolved(GanzhiDay(date, stem, branch, ganzhi, ordinal))
    }

    companion object {
        /** 装配口径：测试 / 生产注入同一份表，查询口径不分叉。 */
        fun from(tables: CalendarTables): GanzhiDayQuery = GanzhiDayQuery(tables)
    }
}
