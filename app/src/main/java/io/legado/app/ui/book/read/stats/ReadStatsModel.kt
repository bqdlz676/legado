package io.legado.app.ui.book.read.stats

import io.legado.app.core.compute.NumericAggregates
import io.legado.app.core.compute.ReadingStatsAggregator
import io.legado.app.core.chronicle.calendar.CalendarFacade
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floorDiv

/**
 * 阅读统计聚合接线层：事件流落库 → core 纯内核聚合 → 页面展示模型。
 *
 * 分工（不另起一套估速 / 汇总算法）：
 * - 日 / 周 / 月分桶、挂机剔除、跨零点切段、连续天数、精读 / 跳读字数分列，全部归
 *   [ReadingStatsAggregator] 纯内核；本层只做事件转接、日界锚点注入、单书归并与展示归一。
 * - 榜内字数条归一化走 [NumericAggregates.normalizeProgress]，不在本层另写夹紧函数。
 * - 干支日 / 节气由 [CalendarFacade]（core/chronicle）查表推算；表未装载 / 越界落 null，
 *   原因登记 [ReadStatsReport.missingReasons]，不硬编码干支表 / 节气表、不猜占位。
 *
 * 日界口径：锚点 = 本地今日 00:00 epoch 毫秒；日序号 = floor((ts − anchor) / 一日毫秒)，
 * 与内核 `dayIndexOf` 同一纯算术口径；时区偏移由锚点吸收，内核不再做时区换算。
 *
 * 图形化窗口口径（X104）：
 * - 柱图 [WEEK_DAYS] 日、热力 [HEAT_DAYS] 日，均末日为今天，由旧到新排列；
 * - 每日时长 / 字数取内核日桶 `effectiveMs / (closeChars + skippedChars)`，缺桶落 0；
 * - 每日书目数按会话起始时刻归本地日序，身份键 bookUrl 缺回落 bookName，同日去重计数；
 * - 窗口内无记录的日子显 0（柱图零桩 / 热力 0 档底格），不补样例数。
 */
object ReadStatsModel {

    /** 柱图窗口：近 7 日。 */
    const val WEEK_DAYS: Int = 7

    /** 热力窗口：近 30 日。 */
    const val HEAT_DAYS: Int = 30

    /** 一日留痕点（柱图 / 热力共用，不可变纯数据）。 */
    data class DayPoint(
        val date: LocalDate,
        val ms: Long,
        val chars: Int,
        val bookCount: Int,
        val isToday: Boolean,
    )

    /** 单书累计：时长 / 字数 / 页数 + 榜内字数归一（0..1）。 */
    data class ReadStatsBook(
        val bookUrl: String,
        val bookName: String,
        val author: String,
        val ms: Long,
        val chars: Int,
        val pages: Int,
        val bar01: Float,
    )

    /**
     * 整页装配状态（封闭三态，互斥禁 null）：
     * - [Ready]：留痕可读且有事件，图表按真实聚合出图；
     * - [Empty]：留痕可读但事件 0 条，页面出空态，不画假柱 / 假格；
     * - [Failed]：留痕读盘 / 解码异常，[reason] 中文原因上屏，图表不出样例数。
     */
    sealed interface LoadStatus {
        data object Ready : LoadStatus
        data object Empty : LoadStatus
        data class Failed(val reason: String) : LoadStatus
    }

    /** 整页聚合结果；空 / 失败态各计数为 0、列表为空，由页面出兜底态，不留空白槽。 */
    data class ReadStatsReport(
        val status: LoadStatus,
        val week: List<DayPoint>,
        val heat: List<DayPoint>,
        val books: List<ReadStatsBook>,
        val todayMs: Long,
        val todayChars: Int,
        val weekMs: Long,
        val weekChars: Int,
        val totalMs: Long,
        val totalChars: Int,
        val streakDays: Int,
        val activeDays: Int,
        val todayGanzhi: String?,
        val todayTerm: String?,
        val missingReasons: List<String>,
    )

    /**
     * 装配整页报告。
     * @param nowMs 当前时刻（epoch 毫秒，默认系统时钟）；日界锚点由它折本地午夜。
     */
    fun build(nowMs: Long = System.currentTimeMillis()): ReadStatsReport {
        val load = ReadStatsStore.load()
        val zone = ZoneId.systemDefault()
        val todayDate = LocalDate.ofInstant(Instant.ofEpochMilli(nowMs), zone)
        val anchorMs = todayDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayMs = ReadingStatsAggregator.DEFAULT_DAY_MS

        val missing = mutableListOf<String>()
        val facade = CalendarFacade.fromRegistry()
        if (facade == null) {
            missing += "历法表未装载：干支日 / 节气标注回落缺件，不影响时长字数统计"
        }

        when (load) {
            is ReadStatsStore.LoadOutcome.Failed -> return ReadStatsReport(
                status = LoadStatus.Failed(load.reason),
                week = emptyList(),
                heat = emptyList(),
                books = emptyList(),
                todayMs = 0L,
                todayChars = 0,
                weekMs = 0L,
                weekChars = 0,
                totalMs = 0L,
                totalChars = 0,
                streakDays = 0,
                activeDays = 0,
                todayGanzhi = null,
                todayTerm = null,
                missingReasons = missing + "留痕读取异常：${load.reason}",
            )

            is ReadStatsStore.LoadOutcome.Ok -> {
                val events = load.events
                if (events.isEmpty()) {
                    val todayProfile = facade?.describe(todayDate)
                    return ReadStatsReport(
                        status = LoadStatus.Empty,
                        week = emptyList(),
                        heat = emptyList(),
                        books = emptyList(),
                        todayMs = 0L,
                        todayChars = 0,
                        weekMs = 0L,
                        weekChars = 0,
                        totalMs = 0L,
                        totalChars = 0,
                        streakDays = 0,
                        activeDays = 0,
                        todayGanzhi = todayProfile?.dayGanzhi?.ganzhi,
                        todayTerm = todayProfile?.solarTerm?.term?.name,
                        missingReasons = missing,
                    )
                }

                val sessions = events.map {
                    ReadingStatsAggregator.SessionEvent(
                        sessionId = it.id,
                        startedAtMs = it.startedAt.toDouble(),
                        endedAtMs = it.endedAt.toDouble(),
                        startChapter = it.chapterStart,
                        endChapter = it.chapterEnd,
                        charsRead = it.charsRead,
                    )
                }

                val outcome = ReadingStatsAggregator.aggregate(
                    events = sessions,
                    idleThresholdMs = ReadingStatsAggregator.DEFAULT_IDLE_THRESHOLD_MS,
                    anchorMs = anchorMs.toDouble(),
                )

                val buckets = when (outcome) {
                    is ReadingStatsAggregator.StatsOutcome.Aggregated -> outcome.day.buckets
                    is ReadingStatsAggregator.StatsOutcome.PartiallyAggregated -> outcome.stats.buckets
                    is ReadingStatsAggregator.StatsOutcome.Empty -> emptyList()
                    is ReadingStatsAggregator.StatsOutcome.InsufficientData -> {
                        return ReadStatsReport(
                            status = LoadStatus.Failed(outcome.reason),
                            week = emptyList(),
                            heat = emptyList(),
                            books = emptyList(),
                            todayMs = 0L,
                            todayChars = 0,
                            weekMs = 0L,
                            weekChars = 0,
                            totalMs = 0L,
                            totalChars = 0,
                            streakDays = 0,
                            activeDays = 0,
                            todayGanzhi = null,
                            todayTerm = null,
                            missingReasons = missing + "留痕数据非法：${outcome.reason}",
                        )
                    }
                }

                val streak = when (outcome) {
                    is ReadingStatsAggregator.StatsOutcome.Aggregated -> outcome.day.streakDays
                    is ReadingStatsAggregator.StatsOutcome.PartiallyAggregated -> outcome.stats.streakDays
                    else -> 0
                }

                val dayIndexNow = floorDiv((nowMs - anchorMs), dayMs.toLong()).toInt()
                val todayBucket = buckets.firstOrNull { it.windowIndex == dayIndexNow }
                val weekIndex = floorDiv(dayIndexNow, ReadingStatsAggregator.DEFAULT_WEEK_DAYS)
                val weekBucket = buckets.firstOrNull {
                    floorDiv(it.windowIndex, ReadingStatsAggregator.DEFAULT_WEEK_DAYS) == weekIndex
                }

                val totalMs = buckets.sumOf { it.effectiveMs.toLong() }
                val totalChars = buckets.sumOf { it.closeChars + it.skippedChars }
                val activeDays = buckets.map { it.windowIndex }.distinct().size

                // 书目按日归并：挂机超阈段与时长桶同口径剔除；会话起始时刻落本地日序，
                // 身份键 bookUrl 缺回落 bookName / 会话 id，同日去重计数。
                val idleMs = ReadingStatsAggregator.DEFAULT_IDLE_THRESHOLD_MS
                val booksByDay = HashMap<Int, MutableSet<String>>()
                events.filter { (it.endedAt - it.startedAt).toDouble() <= idleMs }.forEach { ev ->
                    val dayIndex = floorDiv(ev.startedAt - anchorMs, dayMs.toLong()).toInt()
                    val key = ev.bookUrl.ifBlank { ev.bookName.ifBlank { ev.id } }
                    booksByDay.getOrPut(dayIndex) { LinkedHashSet() }.add(key)
                }
                val bucketByIndex = buckets.associateBy { it.windowIndex }

                fun series(windowDays: Int): List<DayPoint> =
                    (windowDays - 1 downTo 0).map { offset ->
                        val date = todayDate.minusDays(offset.toLong())
                        val dayIndex = dayIndexNow - offset
                        val bucket = bucketByIndex[dayIndex]
                        DayPoint(
                            date = date,
                            ms = bucket?.effectiveMs?.toLong() ?: 0L,
                            chars = (bucket?.closeChars ?: 0) + (bucket?.skippedChars ?: 0),
                            bookCount = booksByDay[dayIndex]?.size ?: 0,
                            isToday = dayIndex == dayIndexNow,
                        )
                    }

                val todayProfile = facade?.describe(todayDate)
                return ReadStatsReport(
                    status = LoadStatus.Ready,
                    week = series(WEEK_DAYS),
                    heat = series(HEAT_DAYS),
                    books = mergeBooks(events),
                    todayMs = todayBucket?.effectiveMs?.toLong() ?: 0L,
                    todayChars = (todayBucket?.closeChars ?: 0) + (todayBucket?.skippedChars ?: 0),
                    weekMs = weekBucket?.effectiveMs?.toLong() ?: 0L,
                    weekChars = (weekBucket?.closeChars ?: 0) + (weekBucket?.skippedChars ?: 0),
                    totalMs = totalMs,
                    totalChars = totalChars,
                    streakDays = streak,
                    activeDays = activeDays,
                    todayGanzhi = todayProfile?.dayGanzhi?.ganzhi,
                    todayTerm = todayProfile?.solarTerm?.term?.name,
                    missingReasons = missing,
                )
            }
        }
    }

    /**
     * 单书归并：剔除挂机超阈段后按书卷身份分组；榜内字数条按最大字数归一。
     * 身份键优先 bookUrl，缺 URL 回落书名；书名 / 作者取组内首条非空值。
     */
    private fun mergeBooks(events: List<ReadStatsEvent>): List<ReadStatsBook> {
        val idleMs = ReadingStatsAggregator.DEFAULT_IDLE_THRESHOLD_MS
        val retained = events.filter { (it.endedAt - it.startedAt).toDouble() <= idleMs }
        if (retained.isEmpty()) return emptyList()

        val grouped = retained.groupBy { it.bookUrl.ifBlank { it.bookName.ifBlank { it.id } } }
        val ranked = grouped.map { (key, list) ->
            ReadStatsBook(
                bookUrl = key,
                bookName = list.firstOrNull { it.bookName.isNotBlank() }?.bookName ?: key,
                author = list.firstOrNull { it.author.isNotBlank() }?.author.orEmpty(),
                ms = list.sumOf { it.endedAt - it.startedAt },
                chars = list.sumOf { it.charsRead },
                pages = list.sumOf { it.pageCount },
                bar01 = 0f,
            )
        }.sortedByDescending { it.chars }

        val maxChars = ranked.maxOfOrNull { it.chars } ?: 0
        return ranked.map { book ->
            book.copy(
                bar01 = NumericAggregates.normalizeProgress(book.chars.toFloat(), 0f, maxChars.toFloat()),
            )
        }
    }
}
