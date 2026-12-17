package io.legado.app.help.annual

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 年度阅读年报纯聚合层（规格 原文-03 §3「阅读统计年报」）。
 *
 * 职责边界：
 * - 本层只做纯数据归并与排序，不依赖 Android 实体、Room 或 Context；实体到 DTO 的转接归 Repository。
 * - 空数据返回全 0 / 空列表且 [AnnualReport.hasData] = false，不造样例数、不留空白态。
 * - 榜单并列稳定排序：次数降序，平局按条目名升序，名次不随输入顺序漂移。
 * - 数据源未闭合的指标在报告上显式标注（`*SourceOpen = false` + [AnnualReport.missingReasons]），
 *   不造假数据源、不猜占位。
 */

/** 一条逐日阅读明细（Room 实体经 Adapter 转成的纯数据）。 */
data class AnnualRecord(
    val bookKey: String,
    val bookName: String,
    val author: String,
    val readTimeMs: Long,
    val charsRead: Int,
    val pages: Int,
    val endedAt: Long,
)

/** 查字榜条目：字 / 词条 + 年内出现次数。 */
data class AnnualToken(
    val token: String,
    val count: Int,
)

/** 人物榜条目：人名 + 年内关联次数。 */
data class AnnualPerson(
    val name: String,
    val count: Int,
)

/**
 * 最慢书条目。
 *
 * [averageChapterMinutes]：规格口径为「平均每章停留时间最长」；基线章级停留明细未闭合时为 null，
 * [available] 为 false，UI 按无数据兜底文案展示，不把累计时长冒充成章均时长。
 */
data class AnnualSlowestBook(
    val title: String,
    val totalMinutes: Long,
    val averageChapterMinutes: Long?,
    val available: Boolean,
)

/** 年度阅读年报纯数据快照。 */
data class AnnualReport(
    val year: Int,
    val bookCount: Int,
    val totalMinutes: Long,
    val topHour: Int?,
    val hourLabel: String,
    val readerPersona: String,
    val topTokens: List<AnnualToken>,
    val topPersons: List<AnnualPerson>,
    val slowestBook: AnnualSlowestBook,
    val totalChars: Long,
    val totalBubbleClicks: Int,
    val hasData: Boolean,
    val tokenSourceOpen: Boolean,
    val personSourceOpen: Boolean,
    val bubbleClickSourceOpen: Boolean,
    val missingReasons: List<String>,
)

/** 年报聚合纯函数集合。 */
object AnnualReportAggregator {

    /** 查字榜上限：规格 top 10。 */
    const val TOKEN_TOP_N: Int = 10

    /** 人物榜上限：规格 top 5。 */
    const val PERSON_TOP_N: Int = 5

    /**
     * 按指定年份聚合年报。
     *
     * @param records 逐日阅读明细（未做年份过滤时在此收口）
     * @param tokenCounts 查字词条计数，键为字 / 词条，值为次数；无数据源传空表
     * @param personCounts 人物关联计数；无访问日志传空表
     * @param bubbleClicks 气泡点击计数；无点击日志传空表
     * @param year 统计年份（公历本地日界口径）
     */
    fun aggregate(
        records: List<AnnualRecord>,
        tokenCounts: Map<String, Int>,
        personCounts: Map<String, Int>,
        bubbleClicks: Map<String, Int>,
        year: Int,
    ): AnnualReport {
        val zone = ZoneId.systemDefault()
        val yearStart = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val yearEnd = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

        val inYear = records.filter { it.endedAt in yearStart until yearEnd }
        val missingReasons = mutableListOf<String>()

        if (tokenCounts.isEmpty()) missingReasons.add("查字记录无数据源，待接")
        if (personCounts.isEmpty()) missingReasons.add("人物访问日志无数据源，待接")
        if (bubbleClicks.isEmpty()) missingReasons.add("气泡点击日志无数据源，待接")

        if (inYear.isEmpty()) {
            return AnnualReport(
                year = year,
                bookCount = 0,
                totalMinutes = 0L,
                topHour = null,
                hourLabel = "",
                readerPersona = "",
                topTokens = emptyList(),
                topPersons = emptyList(),
                slowestBook = AnnualSlowestBook("", 0L, null, available = false),
                totalChars = 0L,
                totalBubbleClicks = 0,
                hasData = false,
                tokenSourceOpen = tokenCounts.isNotEmpty(),
                personSourceOpen = personCounts.isNotEmpty(),
                bubbleClickSourceOpen = bubbleClicks.isNotEmpty(),
                missingReasons = missingReasons,
            )
        }

        val bookCount = inYear.groupBy { it.bookKey.ifBlank { it.bookName } }.size
        val totalMinutes = inYear.sumOf { it.readTimeMs } / 60_000L
        val totalChars = inYear.sumOf { it.charsRead.toLong() }
        val totalBubbleClicks = bubbleClicks.values.sum()

        val hourBuckets = IntArray(24)
        inYear.forEach { record ->
            val hour = Instant.ofEpochMilli(record.endedAt).atZone(zone).hour
            if (hour in 0..23) hourBuckets[hour] += 1
        }
        val topHour = hourBuckets.indices.maxByOrNull { hourBuckets[it] }
        val hourLabel = topHour?.let { hourLabelOf(it) }.orEmpty()
        val persona = topHour?.let { readerPersonaOf(it) }.orEmpty()

        val topTokens = tokenCounts.entries
            .map { AnnualToken(it.key, it.value) }
            .sortedWith(compareByDescending<AnnualToken> { it.count }.thenBy { it.token })
            .take(TOKEN_TOP_N)

        val topPersons = personCounts.entries
            .map { AnnualPerson(it.key, it.value) }
            .sortedWith(compareByDescending<AnnualPerson> { it.count }.thenBy { it.name })
            .take(PERSON_TOP_N)

        val slowestBook = inYear
            .groupBy { it.bookKey.ifBlank { it.bookName } }
            .map { (key, rows) ->
                val title = rows.firstOrNull { it.bookName.isNotBlank() }?.bookName ?: key
                AnnualSlowestBook(
                    title = title,
                    totalMinutes = rows.sumOf { it.readTimeMs } / 60_000L,
                    averageChapterMinutes = null,
                    available = true,
                )
            }
            .maxByOrNull { it.totalMinutes }
            ?.also {
                missingReasons.add("章级停留时长明细无数据源，最慢书按累计时长兜底")
            }
            ?: AnnualSlowestBook("", 0L, null, available = false)

        return AnnualReport(
            year = year,
            bookCount = bookCount,
            totalMinutes = totalMinutes,
            topHour = topHour,
            hourLabel = hourLabel,
            readerPersona = persona,
            topTokens = topTokens,
            topPersons = topPersons,
            slowestBook = slowestBook,
            totalChars = totalChars,
            totalBubbleClicks = totalBubbleClicks,
            hasData = true,
            tokenSourceOpen = tokenCounts.isNotEmpty(),
            personSourceOpen = personCounts.isNotEmpty(),
            bubbleClickSourceOpen = bubbleClicks.isNotEmpty(),
            missingReasons = missingReasons,
        )
    }

    /** 时段口语标签：如 22 点 → 「晚上 10 点」。 */
    fun hourLabelOf(hour: Int): String {
        val safe = hour.coerceIn(0, 23)
        val period = when (safe) {
            in 0..5 -> "凌晨"
            in 6..8 -> "早上"
            in 9..11 -> "上午"
            in 12..13 -> "中午"
            in 14..17 -> "下午"
            else -> "晚上"
        }
        val twelve = if (safe % 12 == 0) 12 else safe % 12
        return "$period $twelve 点"
    }

    /** 读者画像口径：夜读 / 晨间 / 日间三型，按最常读时段归并。 */
    fun readerPersonaOf(hour: Int): String = when (hour.coerceIn(0, 23)) {
        in 18..23 -> "夜读型读者"
        in 6..11 -> "晨间型读者"
        else -> "日间型读者"
    }

    /**
     * 下一次年报推送时刻：每年 12 月 31 日 20:00（本地时区）。
     *
     * 边界口径：当前时刻已越过本年推送点（含恰为 20:00:00，视为本年已推）则回落下一年；
     * 未到则保留本年推送点。纯函数，可直接 JVM 单测。
     */
    fun nextAnnualPushTime(now: Long): Long {
        val zone = ZoneId.systemDefault()
        val nowLocal = Instant.ofEpochMilli(now).atZone(zone)
        val thisYear = LocalDateTime.of(nowLocal.year, 12, 31, 20, 0)
        val thisYearPush = thisYear.atZone(zone).toInstant().toEpochMilli()
        return if (now >= thisYearPush) {
            thisYear.plusYears(1).atZone(zone).toInstant().toEpochMilli()
        } else {
            thisYearPush
        }
    }
}
