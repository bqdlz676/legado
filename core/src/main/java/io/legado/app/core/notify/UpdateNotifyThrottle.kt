package io.legado.app.core.notify

/**
 * 更新提醒节流聚合（纯决策内核，零平台依赖）。
 *
 * 为什么归 core：多本书陆续来新章时，「现在发一条聚合通知还是压后」是一套可在纯 JVM
 * 下单测的规则判定，不持有通知渠道、不读写存储、不读系统时钟；当前时间、上次发送时间、
 * 本小时已发条数全部由入参带入。本件不 import `android.*`、`androidx.*`、
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 * 真正拉起通知、落冷却记录、排期重发归接线层，本件只出封闭的 [ThrottleResult] 结论。
 *
 * 〔口径冻结〕
 * - 聚合：同一书在本批内多次更新合并为一条，章序号取最大值，合并条数 = 原始事件条数；
 *   聚合窗 [DEFAULT_AGGREGATION_WINDOW_MS] 用于判断该书最新事件是否已「成熟可发」。
 * - 冷却：同书上次发送时间距当前时间不足 [DEFAULT_COOLING_WINDOW_MS] 即压后，避免短时间
 *   内同一本书反复弹通知。
 * - 全局上限：本小时已发条数加上本次待发条数不得超过 [DEFAULT_HOURLY_CAP]，超出部分压后。
 * - 静默时段：按分钟位判定，支持跨夜（起 > 止）；静默内一律压后，不看冷却与上限。
 * - 任何残缺 / 非法输入（空事件、时间戳非正或乱序、上限 ≤0、时段非法、书 id 为空）一律落
 *   封闭边界分支；禁 `null` 兜底、禁静默降级、禁空白态。
 */
object UpdateNotifyThrottle {

    /**
     * 每书冷却窗默认值（毫秒）。
     *
     * 依据：规格切片未给冷却窗数字（见交付报告兜底声明），30 分钟为兜底口径——同一本书
     * 半小时内的多次新章更新只提醒一次；阈值集中此处定义，分支内不散落魔法数。
     */
    const val DEFAULT_COOLING_WINDOW_MS: Long = 30L * 60_000L

    /**
     * 全局每小时通知条数上限默认值（条）。
     *
     * 依据：规格切片未给上限数字，5 条 / 小时为兜底口径，防止批量同步后通知轰炸；
     * 上限必须 > 0，≤0 落 [ThrottleResult.CapInvalid]。
     */
    const val DEFAULT_HOURLY_CAP: Int = 5

    /**
     * 静默时段起始分钟（一天内分钟位，0..1439，默认 23:00）。
     *
     * 依据：规格切片未给静默时段数字，23:00–07:00 为兜底夜间静默；与 [DEFAULT_QUIET_END_MINUTE]
     * 起 > 止，属合法跨夜时段。
     */
    const val DEFAULT_QUIET_START_MINUTE: Int = 23 * 60

    /**
     * 静默时段结束分钟（一天内分钟位，0..1439，默认 07:00）。
     *
     * 依据：与 [DEFAULT_QUIET_START_MINUTE] 配对构成跨夜静默；起 == 止 或起 < 止 之外的
     * 非法组合落 [ThrottleResult.QuietHoursInvalid]。
     */
    const val DEFAULT_QUIET_END_MINUTE: Int = 7 * 60

    /**
     * 聚合窗默认值（毫秒）。
     *
     * 依据：规格切片未给聚合窗数字，5 分钟为兜底口径——最新事件距当前时间不足一个聚合窗，
     * 视为窗口尚未收口，压后等待后续更新并入；超过窗长才视为成熟可发。
     */
    const val DEFAULT_AGGREGATION_WINDOW_MS: Long = 5L * 60_000L

    /** 一天分钟数：静默时段按分钟位判定，边界值 0..1439 以此为界。 */
    private const val MINUTES_PER_DAY: Int = 24 * 60

    /** 一分钟毫秒数：当前时间戳换算分钟位用，不读系统时钟。 */
    private const val MILLIS_PER_MINUTE: Long = 60_000L

    /**
     * 一条章节更新事件（不可变纯数据；判定函数只读它，不就地改字段）。
     *
     * @param bookId 稳定书标识；空白串落 [ThrottleResult.MissingBookId]。
     * @param chapter 章序号；同书聚合时取最大值。
     * @param timestampMillis 事件时间戳（毫秒，必须 > 0）；非正或整批乱序落 [ThrottleResult.TimeInvalid]。
     */
    data class UpdateEvent(
        val bookId: String,
        val chapter: Int,
        val timestampMillis: Long,
    )

    /**
     * 聚合后的单书更新摘要（一条待发 / 压后通知对应一本书）。
     *
     * @param bookId 书标识，与入参事件一致。
     * @param latestChapter 同书聚合后保留的最高章序号。
     * @param mergedCount 合并条数：该书在本批被聚合的原始事件条数。
     * @param latestTimestampMillis 该书最新事件时间戳（毫秒），用于成熟度与冷却判定。
     */
    data class BookSummary(
        val bookId: String,
        val latestChapter: Int,
        val mergedCount: Int,
        val latestTimestampMillis: Long,
    )

    /**
     * 压后原因封闭枚举：冷却中 / 超全局上限 / 静默时段 / 聚合等待，穷尽无遗漏。
     *
     * 为什么 sealed enum：接线层按原因分流重发策略（冷却到期重扫、上限余量重排、静默结束补发、
     * 聚合窗收口再并），原因不写进类型就会漏成自由文本无法分支。
     */
    enum class DeferReason {

        /** 同书上次发送仍在冷却窗内，冷却结束后再微批合并发送。 */
        COOLING,

        /** 本小时全局上限已满，余量释放后再排。 */
        OVER_CAP,

        /** 当前处于静默时段，静默结束后补发。 */
        QUIET_HOURS,

        /** 聚合窗尚未收口，压后等待后续更新并入同一条通知。 */
        AGGREGATION_WAIT,
    }

    /**
     * 被压后的单书条目：摘要 + 机器可读原因 + 人读原因留痕。
     *
     * @param summary 聚合后的单书摘要。
     * @param reason 机器可读压后原因。
     * @param reasonText 人读原因说明，供日志 / 回源核对，不参与判定分支。
     */
    data class DeferredBook(
        val summary: BookSummary,
        val reason: DeferReason,
        val reasonText: String,
    )

    /**
     * 节流判定封闭结果：可发 + 压后正常态，加五类边界态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理。
     */
    sealed class ThrottleResult {

        /** 本次立即发送的书与章清单（按 bookId 升序，确定性输出）。 */
        abstract val send: List<BookSummary>?

        /** 被压后清单（按 bookId 升序，各带原因）。 */
        abstract val deferred: List<DeferredBook>?

        /** 正常判定：[send] 为本次可发聚合通知，[deferred] 为压后条目。 */
        data class Decided(
            override val send: List<BookSummary>,
            override val deferred: List<DeferredBook>,
        ) : ThrottleResult()

        /** 无事件：入参事件列表为空；不产任何通知结论。 */
        data class NoEvents(val reason: String) : ThrottleResult() {
            override val send: List<BookSummary>? = null
            override val deferred: List<DeferredBook>? = null
        }

        /** 时间非法：事件时间戳非正、整批乱序（后早于前），或当前时间非正。 */
        data class TimeInvalid(val badEvents: List<UpdateEvent>, val reason: String) : ThrottleResult() {
            override val send: List<BookSummary>? = null
            override val deferred: List<DeferredBook>? = null
        }

        /** 上限非法：全局每小时上限 ≤ 0；阈值无正数意义，整版拒绝交接线层先配参。 */
        data class CapInvalid(val cap: Int, val reason: String) : ThrottleResult() {
            override val send: List<BookSummary>? = null
            override val deferred: List<DeferredBook>? = null
        }

        /** 时段非法：起止分钟越界，或起 ≥ 止且不是跨夜（起 > 止 才是合法跨夜）。 */
        data class QuietHoursInvalid(
            val startMinute: Int,
            val endMinute: Int,
            val reason: String,
        ) : ThrottleResult() {
            override val send: List<BookSummary>? = null
            override val deferred: List<DeferredBook>? = null
        }

        /** 缺书标识：存在空白书 id；书标识为空无法聚合与回源，整版拒绝。 */
        data class MissingBookId(val reason: String) : ThrottleResult() {
            override val send: List<BookSummary>? = null
            override val deferred: List<DeferredBook>? = null
        }
    }

    /**
     * 对一批章节更新事件出节流聚合判定结论。
     *
     * 校验顺序（前置闸在前，任一闸命中即返回，不继续聚合）：
     * 无事件 → 缺书标识 → 时间非法 → 上限非法 → 时段非法 → 逐书判定。
     * 逐书压后优先级：静默时段 → 冷却中 → 聚合等待 → 超全局上限；同优先级内按 bookId 升序。
     * 纯函数：不读网络、不读写存储、不改入参；同一入参两次调用结论逐字段一致。
     *
     * @param events 本批更新事件；顺序即到达顺序，时间戳须非正且非递减。
     * @param nowMillis 当前时间戳（毫秒，必须 > 0）；由入参带入，本件不读系统时钟。
     * @param lastSentAt 各书上次发送时间戳（毫秒）；缺省视为从未发送。
     * @param alreadySentInLastHour 本小时已发通知条数；与本次待发合计不得超 [hourlyCap]。
     * @param coolingWindowMs 每书冷却窗（毫秒）；默认 [DEFAULT_COOLING_WINDOW_MS]。
     * @param hourlyCap 全局每小时上限（条）；必须 > 0，默认 [DEFAULT_HOURLY_CAP]。
     * @param quietStartMinute 静默起始分钟（0..1439）；默认 [DEFAULT_QUIET_START_MINUTE]。
     * @param quietEndMinute 静默结束分钟（0..1439）；默认 [DEFAULT_QUIET_END_MINUTE]。
     * @param aggregationWindowMs 聚合窗（毫秒）；默认 [DEFAULT_AGGREGATION_WINDOW_MS]。
     */
    fun throttle(
        events: List<UpdateEvent>,
        nowMillis: Long,
        lastSentAt: Map<String, Long> = emptyMap(),
        alreadySentInLastHour: Int = 0,
        coolingWindowMs: Long = DEFAULT_COOLING_WINDOW_MS,
        hourlyCap: Int = DEFAULT_HOURLY_CAP,
        quietStartMinute: Int = DEFAULT_QUIET_START_MINUTE,
        quietEndMinute: Int = DEFAULT_QUIET_END_MINUTE,
        aggregationWindowMs: Long = DEFAULT_AGGREGATION_WINDOW_MS,
    ): ThrottleResult {
        if (events.isEmpty()) {
            return ThrottleResult.NoEvents("事件列表为空，无可判定的更新提醒")
        }

        if (events.any { it.bookId.isBlank() }) {
            return ThrottleResult.MissingBookId("存在空白书 id，无法聚合与回源；请接线层补齐书标识后再判定")
        }

        val badEvents = collectTimeInvalid(events, nowMillis)
        if (badEvents.isNotEmpty()) {
            return ThrottleResult.TimeInvalid(
                badEvents = badEvents,
                reason = "事件时间戳非正 / 整批乱序 / 当前时间非正，时间轴不可信，拒绝判定",
            )
        }

        if (hourlyCap <= 0) {
            return ThrottleResult.CapInvalid(
                cap = hourlyCap,
                reason = "全局每小时上限 $hourlyCap 非正数，阈值无意义；请接线层先配正数上限",
            )
        }

        if (!quietHoursLegal(quietStartMinute, quietEndMinute)) {
            return ThrottleResult.QuietHoursInvalid(
                startMinute = quietStartMinute,
                endMinute = quietEndMinute,
                reason = "静默时段 ${quietStartMinute}..${quietEndMinute} 非法：分钟须在 0..1439，起 > 止 才是合法跨夜，起 == 止 或起 < 止 越界均拒绝",
            )
        }

        val summaries = aggregate(events)
        val minuteOfDay = minuteOfDay(nowMillis)
        val quietNow = inQuietHours(minuteOfDay, quietStartMinute, quietEndMinute)

        val deferred = mutableListOf<DeferredBook>()
        val eligible = mutableListOf<BookSummary>()

        for (summary in summaries) {
            when {
                quietNow -> deferred += DeferredBook(
                    summary = summary,
                    reason = DeferReason.QUIET_HOURS,
                    reasonText = "当前处于静默时段 ${quietStartMinute}..${quietEndMinute}（分钟位 $minuteOfDay），压后待静默结束补发",
                )

                inCooling(summary.bookId, nowMillis, lastSentAt, coolingWindowMs) -> deferred += DeferredBook(
                    summary = summary,
                    reason = DeferReason.COOLING,
                    reasonText = "同书上次发送仍在 ${coolingWindowMs}ms 冷却窗内，压后待冷却结束微批合并",
                )

                !mature(summary.latestTimestampMillis, nowMillis, aggregationWindowMs) -> deferred += DeferredBook(
                    summary = summary,
                    reason = DeferReason.AGGREGATION_WAIT,
                    reasonText = "最新事件距当前时间不足聚合窗 ${aggregationWindowMs}ms，窗口未收口，压后等待后续更新并入",
                )

                else -> eligible += summary
            }
        }

        val remaining = hourlyCap - alreadySentInLastHour
        val send: List<BookSummary>
        val overCap: List<BookSummary>
        if (remaining >= eligible.size) {
            send = eligible
            overCap = emptyList()
        } else {
            send = eligible.take(remaining.coerceAtLeast(0))
            overCap = eligible.drop(remaining.coerceAtLeast(0))
        }

        for (summary in overCap) {
            deferred += DeferredBook(
                summary = summary,
                reason = DeferReason.OVER_CAP,
                reasonText = "本小时全局上限 $hourlyCap 已满（已发 $alreadySentInLastHour 条），压后待余量释放",
            )
        }

        return ThrottleResult.Decided(
            send = send.sortedBy { it.bookId },
            deferred = deferred.sortedBy { it.summary.bookId },
        )
    }

    /**
     * 聚合：按书 id 分组，章序号取最大值，合并条数 = 原始事件条数，最新时间戳取最大值。
     *
     * 为什么单独抽出：聚合口径是通知合并的核心规则，单独成函数便于单测与后续调参。
     */
    private fun aggregate(events: List<UpdateEvent>): List<BookSummary> {
        return events.groupBy { it.bookId }
            .map { (bookId, bookEvents) ->
                BookSummary(
                    bookId = bookId,
                    latestChapter = bookEvents.maxOf { it.chapter },
                    mergedCount = bookEvents.size,
                    latestTimestampMillis = bookEvents.maxOf { it.timestampMillis },
                )
            }
            .sortedBy { it.bookId }
    }

    /**
     * 时间非法收集：当前时间非正、事件时间戳 ≤0、或相邻事件乱序（后早于前）。
     *
     * 乱序时把越靠后的那条列入留痕，便于接线层定位出错事件；同时间戳不算乱序（允许并发同刻）。
     */
    private fun collectTimeInvalid(events: List<UpdateEvent>, nowMillis: Long): List<UpdateEvent> {
        val bad = mutableListOf<UpdateEvent>()
        if (nowMillis <= 0) {
            bad += events.first()
        }
        for (event in events) {
            if (event.timestampMillis <= 0L) bad += event
        }
        for (index in 1 until events.size) {
            if (events[index].timestampMillis < events[index - 1].timestampMillis) {
                bad += events[index]
            }
        }
        return bad.distinct()
    }

    /** 时段合法性：起止分钟均在 0..1439；起 > 止 为合法跨夜，起 < 止 为合法同夜，起 == 止 非法。 */
    private fun quietHoursLegal(startMinute: Int, endMinute: Int): Boolean {
        if (startMinute !in 0 until MINUTES_PER_DAY) return false
        if (endMinute !in 0 until MINUTES_PER_DAY) return false
        return startMinute != endMinute
    }

    /** 当前分钟位是否落在静默段；跨夜（起 > 止）按「≥ 起 或 < 止」判定，同夜按闭开区间 [起, 止)。 */
    private fun inQuietHours(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        return if (startMinute > endMinute) {
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        } else {
            minuteOfDay >= startMinute && minuteOfDay < endMinute
        }
    }

    /** 冷却判定：上次发送记录存在且距当前时间不足冷却窗；无记录或记录非正视为从未发送。 */
    private fun inCooling(
        bookId: String,
        nowMillis: Long,
        lastSentAt: Map<String, Long>,
        coolingWindowMs: Long,
    ): Boolean {
        val lastSent = lastSentAt[bookId] ?: return false
        if (lastSent <= 0L) return false
        val elapsed = nowMillis - lastSent
        return elapsed >= 0L && elapsed < coolingWindowMs
    }

    /** 成熟度：最新事件时间戳距当前时间已超过聚合窗，视为窗口收口、可并入本次发送。 */
    private fun mature(latestTimestampMillis: Long, nowMillis: Long, aggregationWindowMs: Long): Boolean {
        return nowMillis - latestTimestampMillis >= aggregationWindowMs
    }

    /** 由当前时间戳推一天内分钟位；当前时间已在前置闸验过为正，取模结果落 0..1439。 */
    private fun minuteOfDay(nowMillis: Long): Int {
        return ((nowMillis / MILLIS_PER_MINUTE) % MINUTES_PER_DAY).toInt()
    }
}
