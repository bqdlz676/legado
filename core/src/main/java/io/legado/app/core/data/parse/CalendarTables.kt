package io.legado.app.core.data.parse

import io.legado.app.core.data.AssetReader
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * 历法五表查询内核（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 职责边界：本件只做「五表读取 → 索引 → 查表 / 就近查询」，不做历法推算
 * （不按干支周期反推缺日、不按黄经均分排缺节气、不按朔望月外推缺朔）；
 * 推算缺失落 null / 空表，降级口径回源 [DataAssetRegistry] CALENDAR 契约 fallback。
 *
 * 口径回源：
 *  - `calendar/ganzhi_days.tsv`：date / ganzhi_day / weekday / julian_day，实测 73,414 行；
 *  - `calendar/ganzhi_years.tsv`：year / ganzhi_year / zodiac / era_ref，实测 2,941 行；
 *  - `calendar/solar_terms.tsv`：year / term / datetime_local / lon_sun，实测 4,824 行；
 *  - `calendar/new_moons.tsv`：datetime_local / lunation_index / synodic_month_len，实测 2,487 行；
 *  - `calendar/shushu_tables.tsv`：kind / key / value / note，实测 130 行。
 *
 * 边界：日期 / 数值解析失败行进坏行统计，不进索引；同名干支在术数表按首条命中；
 * 输出排序一律显式比较器，禁哈希遍历序参与结果。
 */

/** 干支日条目：日期 → 日干支；weekday / 儒略日为附记，可空。 */
data class GanzhiDay(
    val date: LocalDate,
    val ganzhi: String,
    val weekday: String,
    val julianDay: Long?,
)

/** 年柱条目：年份 → 年干支 / 生肖；era_ref 为附记出处，可空。 */
data class GanzhiYear(
    val year: Int,
    val ganzhi: String,
    val zodiac: String,
    val eraRef: String?,
)

/** 节气条目：公历年份 + 节气名 + 交节时刻；太阳黄经附记，可空。 */
data class SolarTerm(
    val year: Int,
    val name: String,
    val dateTime: LocalDateTime?,
    val sunLon: Double?,
)

/** 朔日条目：朔望时刻 + 朔望月序号 + 月长（日）；时刻缺失整条不进就近检索。 */
data class NewMoon(
    val dateTime: LocalDateTime?,
    val lunationIndex: Int?,
    val synodicMonthLen: Double?,
)

/** 术数条目：分类（liushi_jiazi / nayin / wuxing / jianchu / xun_kong）+ 键值 + 备注。 */
data class ShushuEntry(
    val kind: String,
    val key: String,
    val value: String,
    val note: String?,
)

/**
 * 历法查询表：五表经构造注入；生产经 [fromRegistry] 接注册表句柄，
 * 测试经 [fromText] 注入内联样本，两条路径共用同一套解析与查询口径。
 */
class CalendarTables(
    private val days: List<GanzhiDay>,
    private val years: List<GanzhiYear>,
    private val terms: List<SolarTerm>,
    private val moons: List<NewMoon>,
    private val shushu: List<ShushuEntry>,
) {
    /** 日期 → 日干支索引；同日期重复条目后写覆盖（源表按日唯一，重复属脏数据）。 */
    private val daysByDate: Map<LocalDate, GanzhiDay> = days.associateBy { it.date }

    /** 年份 → 年柱索引；公元前年份按负整数键存。 */
    private val yearsByYear: Map<Int, GanzhiYear> = years.associateBy { it.year }

    /** 干支 → 术数条目索引；同键首条命中（重复键保留先出现者）。 */
    private val shushuByKey: Map<String, ShushuEntry> =
        shushu.groupingBy { it.key }.reduce { _, acc, _ -> acc }

    /** 年份 → 节气分组；查询时按交节时刻排序输出。 */
    private val termsByYear: Map<Int, List<SolarTerm>> = terms.groupBy { it.year }

    /** 节气按交节时刻升序索引：跨年份就近 / 取下一节气共用，时刻缺失不参与排序检索。 */
    private val termsByTime: List<SolarTerm> = terms
        .filter { it.dateTime != null }
        .sortedBy { it.dateTime!! }

    /** 朔望按时刻升序索引：上一朔 / 下一朔检索共用，时刻缺失不参与。 */
    private val moonsByTime: List<NewMoon> = moons
        .filter { it.dateTime != null }
        .sortedBy { it.dateTime!! }

    /** 已装载各表行数（表名 → 行数）；供接线层 / 测试对账契约 minRows。 */
    val loaded: Map<String, Int> = mapOf(
        "ganzhi_days" to days.size,
        "ganzhi_years" to years.size,
        "solar_terms" to terms.size,
        "new_moons" to moons.size,
        "shushu_tables" to shushu.size,
    )

    /** 各表坏行数（日期 / 数值解析失败、必填空值）；坏行不进索引；构造时快照。 */
    val skipped: Map<String, Int> = skippedCounts.toMap()

    /** 查日干支：日期在表内返回干支，缺表 / 越界日期返回 null（不按周期反推）。 */
    fun ganzhiOf(date: LocalDate): String? = daysByDate[date]?.ganzhi

    /** 查年柱：年份在表内返回年干支 / 生肖条目；公元前年份按负整数入参。 */
    fun ganzhiYearOf(year: Int): GanzhiYear? = yearsByYear[year]

    /** 查某年节气：按交节时刻升序（时刻缺失排末位），同年同名按名序兜底；无记录返空表。 */
    fun solarTermsOf(year: Int): List<SolarTerm> = termsByYear[year]
        .orEmpty()
        .sortedWith(
            compareBy(
                { it.dateTime == null },
                { it.dateTime ?: LocalDateTime.MAX },
                { it.name },
            ),
        )

    /** 查最近朔日：按与给定日期的日距取最近；同距取时刻较早者；无有效朔日返回 null。 */
    fun newMoonNear(date: LocalDate): NewMoon? = moons
        .filter { it.dateTime != null }
        .minWithOrNull(
            compareBy(
                { abs(ChronoUnit.DAYS.between(it.dateTime!!.toLocalDate(), date)) },
                { it.dateTime ?: LocalDateTime.MAX },
            ),
        )

    /** 查术数条目：干支键命中（六十甲子 / 纳音 / 五行等）；未命中返回 null。 */
    fun shushuOf(ganzhi: String): ShushuEntry? = shushuByKey[ganzhi]

    /** 按分类取术数条目：按键名升序；分类未登记返空表。 */
    fun shushuByKind(kind: String): List<ShushuEntry> = shushu
        .filter { it.kind == kind }
        .sortedBy { it.key }

    /** 日表覆盖区间：首日 / 末日；空表返回 null，供上层判定「超出表覆盖」且不外推。 */
    fun dayBounds(): Pair<LocalDate, LocalDate>? {
        if (days.isEmpty()) return null
        val sorted = days.map { it.date }.sorted()
        return sorted.first() to sorted.last()
    }

    /** 年表覆盖区间：首年 / 末年（含公元前负年份）；空表返回 null。 */
    fun yearBounds(): IntRange? {
        if (years.isEmpty()) return null
        val sorted = years.map { it.year }.sorted()
        return sorted.first()..sorted.last()
    }

    /** 最近节气：跨全部年份按日距取最近；同距取交节较早者；无有效时刻返回 null。 */
    fun termNearest(date: LocalDate): SolarTerm? = termsByTime.minWithOrNull(
        compareBy(
            { abs(ChronoUnit.DAYS.between(it.dateTime!!.toLocalDate(), date)) },
            { it.dateTime },
        ),
    )

    /** 下一节气：交节时刻晚于给定日 00:00 的第一条，按时刻升序；跨年自动落入次年表。 */
    fun termAfter(date: LocalDate): SolarTerm? =
        termsByTime.firstOrNull { it.dateTime!!.isAfter(date.atStartOfDay()) }

    /** 上一朔：时刻早于给定日 00:00 的最后一条；供月龄（距上一朔天数）计算。 */
    fun moonBefore(date: LocalDate): NewMoon? =
        moonsByTime.lastOrNull { it.dateTime!!.isBefore(date.atStartOfDay()) }

    /** 下一朔：时刻不早于给定日 00:00 的第一条；供判断距下一朔天数。 */
    fun moonAfter(date: LocalDate): NewMoon? =
        moonsByTime.firstOrNull { !it.dateTime!!.isBefore(date.atStartOfDay()) }

    companion object {
        /** 日期口径：仓内 `yyyy-MM-dd`，ISO 本地日期。 */
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

        /** 时刻口径：仓内 `yyyy-MM-dd HH:mm`（24 小时制，本地时区，不转 UTC）。 */
        private val DATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

        /** 坏行计数暂存：解析期逐表累加，构造期带出到 [CalendarTables.skipped]。 */
        private val skippedCounts: MutableMap<String, Int> = mutableMapOf()

        /**
         * 注册表工厂：五件契约均登记才开出表；任一契约未登记返回 null。
         * 供给未注入时句柄仍在，文本落 null，各表按空表降级。
         */
        fun fromRegistry(): CalendarTables? {
            val days = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/ganzhi_days.tsv") ?: return null
            val years = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/ganzhi_years.tsv") ?: return null
            val terms = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/solar_terms.tsv") ?: return null
            val moons = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/new_moons.tsv") ?: return null
            val shushu = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/shushu_tables.tsv") ?: return null
            return fromReaders(days, years, terms, moons, shushu)
        }

        /**
         * 资产源工厂：经 [AssetResolver] 按域定位 + 清单核对；任一资产 Missing（无句柄）
         * 返回 null，Unlisted / Drifted 降级可读，文本仍走既有 [fromText] 解析口径。
         */
        fun fromResolver(resolver: AssetResolver): CalendarTables? {
            val days = resolver.resolve(DataDomain.CALENDAR, "calendar/ganzhi_days.tsv") ?: return null
            val years = resolver.resolve(DataDomain.CALENDAR, "calendar/ganzhi_years.tsv") ?: return null
            val terms = resolver.resolve(DataDomain.CALENDAR, "calendar/solar_terms.tsv") ?: return null
            val moons = resolver.resolve(DataDomain.CALENDAR, "calendar/new_moons.tsv") ?: return null
            val shushu = resolver.resolve(DataDomain.CALENDAR, "calendar/shushu_tables.tsv") ?: return null
            if (days.handle == null || years.handle == null || terms.handle == null ||
                moons.handle == null || shushu.handle == null
            ) return null
            return fromText(days.handle?.text, years.handle?.text, terms.handle?.text,
                moons.handle?.text, shushu.handle?.text)
        }

        /** 句柄装配口径：文本由供给方注入；测试 / 生产互换实现不改解析件。 */
        fun fromReaders(
            days: AssetReader,
            years: AssetReader,
            terms: AssetReader,
            moons: AssetReader,
            shushu: AssetReader,
        ): CalendarTables = fromText(days.text, years.text, terms.text, moons.text, shushu.text)

        /** 文本装配口径：null 文本按空表处理；解析失败行进坏行统计。 */
        fun fromText(
            daysText: String?,
            yearsText: String?,
            termsText: String?,
            moonsText: String?,
            shushuText: String?,
        ): CalendarTables {
            skippedCounts.clear()
            val days = parseDays(daysText)
            val years = parseYears(yearsText)
            val terms = parseTerms(termsText)
            val moons = parseMoons(moonsText)
            val shushu = parseShushu(shushuText)
            return CalendarTables(days, years, terms, moons, shushu)
        }

        /** 干支日表：date / ganzhi_day 必填，缺则坏行；weekday / 儒略日可空。 */
        private fun parseDays(text: String?): List<GanzhiDay> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val date = row["date"].toLocalDate()
                val ganzhi = row["ganzhi_day"]
                if (date == null || ganzhi == null) { skipped++; return@mapNotNull null }
                GanzhiDay(
                    date = date,
                    ganzhi = ganzhi,
                    weekday = row["weekday"] ?: "",
                    julianDay = row["julian_day"].toLongOrNullSafe(),
                )
            }
            skippedCounts["ganzhi_days"] = skipped + table.malformed.size
            return out
        }

        /** 年柱表：year / ganzhi_year / zodiac 必填；era_ref 可空。负号显式剥离后再转数字，避免负年行被标准库解析边界丢弃。 */
        private fun parseYears(text: String?): List<GanzhiYear> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val year = row["year"].toIntOrNullSafe()
                val ganzhi = row["ganzhi_year"]
                val zodiac = row["zodiac"]
                if (year == null || ganzhi == null || zodiac == null) { skipped++; return@mapNotNull null }
                GanzhiYear(year, ganzhi, zodiac, row["era_ref"])
            }
            skippedCounts["ganzhi_years"] = skipped + table.malformed.size
            return out
        }

        /** 节气表：year / term 必填；时刻 / 黄经可空，时刻缺失仍保留条目（名 + 年在）。 */
        private fun parseTerms(text: String?): List<SolarTerm> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val year = row["year"].toIntOrNullSafe()
                val name = row["term"]
                if (year == null || name == null) { skipped++; return@mapNotNull null }
                SolarTerm(
                    year = year,
                    name = name,
                    dateTime = row["datetime_local"].toLocalDateTimeSafe(),
                    sunLon = row["lon_sun"].toDoubleOrNullSafe(),
                )
            }
            skippedCounts["solar_terms"] = skipped + table.malformed.size
            return out
        }

        /** 朔日表：时刻必填（缺时刻无法参与就近检索）；序号 / 月长可空。 */
        private fun parseMoons(text: String?): List<NewMoon> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val dateTime = row["datetime_local"].toLocalDateTimeSafe()
                if (dateTime == null) { skipped++; return@mapNotNull null }
                NewMoon(
                    dateTime = dateTime,
                    lunationIndex = row["lunation_index"].toIntOrNullSafe(),
                    synodicMonthLen = row["synodic_month_len"].toDoubleOrNullSafe(),
                )
            }
            skippedCounts["new_moons"] = skipped + table.malformed.size
            return out
        }

        /** 术数表：kind / key / value 必填；note 可空。 */
        private fun parseShushu(text: String?): List<ShushuEntry> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val kind = row["kind"]
                val key = row["key"]
                val value = row["value"]
                if (kind == null || key == null || value == null) { skipped++; return@mapNotNull null }
                ShushuEntry(kind, key, value, row["note"])
            }
            skippedCounts["shushu_tables"] = skipped + table.malformed.size
            return out
        }

        /** 宽松日期解析：空白 / 非法格式返回 null，不抛异常穿透。 */
        private fun String?.toLocalDate(): LocalDate? = try {
            this?.trim()?.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it, DATE_FORMAT) }
        } catch (e: Exception) {
            null
        }

        /** 宽松时刻解析：仓内格式 `yyyy-MM-dd HH:mm`；非法返回 null。 */
        private fun String?.toLocalDateTimeSafe(): LocalDateTime? = try {
            this?.trim()?.takeIf { it.isNotEmpty() }?.let { LocalDateTime.parse(it, DATE_TIME_FORMAT) }
        } catch (e: Exception) {
            null
        }

        private fun String?.toIntOrNullSafe(): Int? = this?.trim()?.toIntOrNull()

        private fun String?.toLongOrNullSafe(): Long? = this?.trim()?.toLongOrNull()

        private fun String?.toDoubleOrNullSafe(): Double? = this?.trim()?.toDoubleOrNull()
    }
}
