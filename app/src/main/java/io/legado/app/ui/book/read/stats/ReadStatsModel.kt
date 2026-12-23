package io.legado.app.ui.book.read.stats

import io.legado.app.core.compute.NumericAggregates
import io.legado.app.core.compute.ReadingStatsAggregator
import io.legado.app.core.chronicle.calendar.CalendarFacade
import io.legado.app.data.appDb
import io.legado.app.data.entities.ReadDailyRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

    /** 数据来源标注：Room 逐日明细，窗内均为本版起实时收口写入的原生行。 */
    const val SOURCE_ROOM_NATIVE: String = "Room 逐日记录（本版原生）"

    /** 数据来源标注：Room 逐日明细，窗内混有历史回灌推算行（回灌 / 原生可区分）。 */
    const val SOURCE_ROOM_BACKFILL: String = "Room 逐日记录（含历史回灌明细）"

    /** 数据来源标注：事件留痕聚合（新表为空 / 不可读时回落；自本版起记录）。 */
    const val SOURCE_EVENTS: String = "事件留痕聚合（自本版起记录）"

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
        /** 本日图表数据来源：Room 原生 / 回灌标注，或 [SOURCE_EVENTS]（事件流回落聚合）。 */
        val dataSource: String,
        /** 窗内是否含历史回灌推算行：true = 混有回灌明细，false = 仅原生逐日记录。 */
        val hasBackfill: Boolean = false,
    )

    /**
     * 装配过程未捕获异常的兜底空报告：字段口径与内部 Failed 分支一致，
     * 由页面失败态上屏原因，不以样例数据填充。
     */
    fun failedReport(reason: String): ReadStatsReport = ReadStatsReport(
        status = LoadStatus.Failed(reason),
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
        missingReasons = emptyList(),
        dataSource = SOURCE_EVENTS,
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

        // X117 历史回灌：装配前确保事件流已推算落表（进程内一次，事务幂等）；失败不阻断读侧。
        ReadStatsBackfill.ensure()

        // X112 读侧优先：先扫 Room 逐日明细（近 30 日窗口）；非空直接出图，事件流仅作回落口径。
        val roomOutcome = runCatching {
            val toKey = todayDate.toString()
            val fromKey = todayDate.minusDays((HEAT_DAYS - 1).toLong()).toString()
            appDb.readDailyRecordDao.listByRange(fromKey, toKey)
        }
        val roomRows = roomOutcome.getOrNull()
        if (roomOutcome.isSuccess && !roomRows.isNullOrEmpty()) {
            val backfilled = ReadStatsBackfill.backfilledKeys()
            return buildFromRoom(roomRows, backfilled, nowMs, todayDate, anchorMs, missing, facade)
        }
        roomOutcome.exceptionOrNull()?.let { missing += "逐日记录读取异常：${it.javaClass.simpleName}（回落事件留痕聚合）" }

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
                dataSource = SOURCE_EVENTS,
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
                        dataSource = SOURCE_EVENTS,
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
                            dataSource = SOURCE_EVENTS,
                        )
                    }
                }

                val streak = when (outcome) {
                    is ReadingStatsAggregator.StatsOutcome.Aggregated -> outcome.day.streakDays
                    is ReadingStatsAggregator.StatsOutcome.PartiallyAggregated -> outcome.stats.streakDays
                    else -> 0
                }

                val dayIndexNow = (nowMs - anchorMs).floorDiv(dayMs.toLong()).toInt()
                val todayBucket = buckets.firstOrNull { it.windowIndex == dayIndexNow }
                val weekIndex = dayIndexNow.floorDiv(ReadingStatsAggregator.DEFAULT_WEEK_DAYS)
                val weekBucket = buckets.firstOrNull {
                    it.windowIndex.floorDiv(ReadingStatsAggregator.DEFAULT_WEEK_DAYS) == weekIndex
                }

                val totalMs = buckets.sumOf { it.effectiveMs.toLong() }
                val totalChars = buckets.sumOf { it.closeChars + it.skippedChars }
                val activeDays = buckets.map { it.windowIndex }.distinct().size

                // 书目按日归并：挂机超阈段与时长桶同口径剔除；会话起始时刻落本地日序，
                // 身份键 bookUrl 缺回落 bookName / 会话 id，同日去重计数。
                val idleMs = ReadingStatsAggregator.DEFAULT_IDLE_THRESHOLD_MS
                val booksByDay = HashMap<Int, MutableSet<String>>()
                events.filter { (it.endedAt - it.startedAt).toDouble() <= idleMs }.forEach { ev ->
                    val dayIndex = (ev.startedAt - anchorMs).floorDiv(dayMs.toLong()).toInt()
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
                    dataSource = SOURCE_EVENTS,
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

    /**
     * Room 逐日明细装配整页报告（X112 读侧优先口径）。
     *
     * 口径：明细行已是一书一日累加值；日桶时长 / 字数 = 当日各行求和，书目数 = 当日去重身份键数；
     * 单书榜按身份键归并，时长 / 字数 / 页数求和。窗口 = 近 30 日（查询侧已收口），累计合计只覆盖
     * 窗内明细；挂机超阈段不在本表二次判定（写入侧只收已成段会话，剔除归回落聚合内核口径）。
     */
    private fun buildFromRoom(
        rows: List<ReadDailyRecord>,
        backfilled: Set<String>,
        nowMs: Long,
        todayDate: LocalDate,
        anchorMs: Long,
        missing: List<String>,
        facade: CalendarFacade?,
    ): ReadStatsReport {
        val dayMs = ReadingStatsAggregator.DEFAULT_DAY_MS
        val dayIndexNow = (nowMs - anchorMs).floorDiv(dayMs.toLong()).toInt()
        val byKey = rows.groupBy { it.dayKey }

        fun rowsAt(date: LocalDate): List<ReadDailyRecord> = byKey[date.toString()].orEmpty()

        fun series(windowDays: Int): List<DayPoint> =
            (windowDays - 1 downTo 0).map { offset ->
                val date = todayDate.minusDays(offset.toLong())
                val dayIndex = dayIndexNow - offset
                val dayRows = rowsAt(date)
                DayPoint(
                    date = date,
                    ms = dayRows.sumOf { it.readTime },
                    chars = dayRows.sumOf { it.charsRead },
                    bookCount = dayRows.map { it.bookUrl }.distinct().size,
                    isToday = dayIndex == dayIndexNow,
                )
            }

        val todayRows = rowsAt(todayDate)
        val weekRows = (0 until ReadingStatsAggregator.DEFAULT_WEEK_DAYS).flatMap { back ->
            rowsAt(todayDate.minusDays(back.toLong()))
        }
        val totalMs = rows.sumOf { it.readTime }
        val totalChars = rows.sumOf { it.charsRead }
        val activeDays = byKey.keys.count { key -> byKey[key].orEmpty().sumOf { it.readTime } > 0 }

        // 连续天数：从今日向前数，遇零时长日即止；今日为零则连续天数落 0。
        var streak = 0
        var cursor = todayDate
        while (rowsAt(cursor).sumOf { it.readTime } > 0) {
            streak += 1
            cursor = cursor.minusDays(1)
        }

        val todayProfile = facade?.describe(todayDate)
        // 口径标注：窗内任一行命中回灌键集即视为混有回灌明细；与原生行在页头来源注记可区分。
        val hasBackfill = rows.any { "${it.dayKey}|${it.bookUrl}" in backfilled }
        return ReadStatsReport(
            status = LoadStatus.Ready,
            week = series(WEEK_DAYS),
            heat = series(HEAT_DAYS),
            books = mergeBooksRoom(rows),
            todayMs = todayRows.sumOf { it.readTime },
            todayChars = todayRows.sumOf { it.charsRead },
            weekMs = weekRows.sumOf { it.readTime },
            weekChars = weekRows.sumOf { it.charsRead },
            totalMs = totalMs,
            totalChars = totalChars,
            streakDays = streak,
            activeDays = activeDays,
            todayGanzhi = todayProfile?.dayGanzhi?.ganzhi,
            todayTerm = todayProfile?.solarTerm?.term?.name,
            missingReasons = missing,
            dataSource = if (hasBackfill) SOURCE_ROOM_BACKFILL else SOURCE_ROOM_NATIVE,
            hasBackfill = hasBackfill,
        )
    }

    /** Room 明细单书归并：身份键分组，时长 / 字数 / 页数求和，榜内字数条按最大字数归一。 */
    private fun mergeBooksRoom(rows: List<ReadDailyRecord>): List<ReadStatsBook> {
        val grouped = rows.groupBy { it.bookUrl }
        val ranked = grouped.map { (key, list) ->
            ReadStatsBook(
                bookUrl = key,
                bookName = list.firstOrNull { it.bookName.isNotBlank() }?.bookName ?: key,
                author = list.firstOrNull { it.author.isNotBlank() }?.author.orEmpty(),
                ms = list.sumOf { it.readTime },
                chars = list.sumOf { it.charsRead },
                pages = list.sumOf { it.pages },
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
