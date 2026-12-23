package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables

/**
 * 年柱解得条目：年份 → 年干支 / 生肖；era_ref 为出处附记，可空。
 *
 * 口径回源：`calendar/ganzhi_years.tsv`（year / ganzhi_year / zodiac / era_ref）；
 * 公元前年份按负整数入参（如 -841、-221），表内负年份键即负整数。
 */
data class GanzhiYear(
    /** 公元年；公元前为负整数。 */
    val year: Int,
    /** 年干支串（如「己未」）。 */
    val ganzhi: String,
    /** 生肖名（如「羊」）。 */
    val zodiac: String,
    /** 出处附记（年号 / 考订来源）；表内留空为 null，不造占位出处。 */
    val eraRef: String?,
)

/**
 * 年柱查询结论封闭集：命中 / 缺表覆盖。
 * [Missing] 带回中文原因；公元前折算、2100 后外推均不在本层。
 */
sealed interface GanzhiYearResult {

    /** 命中：[entry] 为完整年柱条目。 */
    data class Resolved(val entry: GanzhiYear) : GanzhiYearResult

    /** 缺表覆盖：表未装载 / 年份越界 / 表内缺行；[reason] 带回具体原因。 */
    data class Missing(val reason: String) : GanzhiYearResult
}

/**
 * 年柱查询器：绑定一份 [CalendarTables]，纯查表无推算。
 *
 * 边界：年表实测覆盖 -841 … 2100；区间外年份落 [GanzhiYearResult.Missing]。
 * 2100 之后 ΔT 不确定度增大不外推；早于表首年的公元前年份亦不做 proleptic 推步补值。
 */
class GanzhiYearQuery(private val tables: CalendarTables) {

    /**
     * 查某年柱：表内命中返回 [GanzhiYearResult.Resolved]；越界 / 缺行返回 [GanzhiYearResult.Missing]。
     * 入参支持负整数（公元前）；本函数纯：不读时钟、不抛异常、不联网。
     */
    fun of(year: Int): GanzhiYearResult {
        // 闸门①：表内命中优先。年表键即负整数（公元前），命中即带回完整条目，不被区间闸二次拦截。
        tables.ganzhiYearOf(year)?.let { entry ->
            return GanzhiYearResult.Resolved(
                GanzhiYear(
                    year = year,
                    ganzhi = entry.ganzhi,
                    zodiac = entry.zodiac,
                    eraRef = entry.eraRef,
                ),
            )
        }

        val bounds = tables.yearBounds()
            ?: return GanzhiYearResult.Missing("年柱表未装载，无表可查，不按六十周期反推")

        // 闸门②：越界判定。区间取自表内首末年，负年份按整数序比较。
        if (year !in bounds) {
            return GanzhiYearResult.Missing(
                "超出表覆盖：$year 不在 ${bounds.first}…${bounds.last} 区间内，不外推",
            )
        }

        // 闸门③：表内缺行。年表按年唯一，缺行即数据缺口，不就近取同周期年份顶替。
        val entry = tables.ganzhiYearOf(year)
            ?: return GanzhiYearResult.Missing("年柱表缺 $year 行，不外推补值")

        return GanzhiYearResult.Resolved(
            GanzhiYear(
                year = year,
                ganzhi = entry.ganzhi,
                zodiac = entry.zodiac,
                eraRef = entry.eraRef,
            ),
        )
    }

    /**
     * 生肖单查：表内命中返回生肖；年份未登记 / 表缺返回 null（不按地支反推）。
     */
    fun zodiacOf(year: Int): String? = tables.ganzhiYearOf(year)?.zodiac

    /**
     * 出处附记单查：era_ref 可空；年份未登记返回 null。
     */
    fun eraRefOf(year: Int): String? = tables.ganzhiYearOf(year)?.eraRef

    companion object {
        /** 装配口径：测试 / 生产注入同一份表，查询口径不分叉。 */
        fun from(tables: CalendarTables): GanzhiYearQuery = GanzhiYearQuery(tables)
    }
}
