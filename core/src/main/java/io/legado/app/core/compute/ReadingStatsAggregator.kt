package io.legado.app.core.compute

import kotlin.math.floor
import kotlin.math.floorDiv
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 阅读量与时长统计汇总（纯 JVM 内核，零平台依赖，时间戳与日界锚点由调用方注入）。
 * 为什么归 core：会话级时长 / 字数汇总都是给定纯数据后的规则判定；本件不读时钟、不读全局
 * 状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。统计页 UI 回显、落库、多端同步归接线层。
 *
 * 〔与 W95 [ReadingPaceEstimator] 的分工〕W95 估速（字 / 分钟、剩余时长区间）；本件只做
 * 会话级累计汇总，**不估速、不插值、不出剩余时长区间**，互不持有对方状态。
 * 〔与 W76 [ReadingProgressMemo] 的分工〕W76 记忆续读位置（章锚 + 百分比 + 版式指纹）；
 * 本件**不存进度、不回忆落点、不合并多端位置**，只汇总统计口径。
 *
 * 〔口径冻结〕时间戳为 epoch 毫秒（Double，以便 NaN / Infinity 可显式判定），调用方注入，
 * 内核不读时钟、不调系统日历、不引日期库。日界由 [anchorMs] 与 [dayMs] 纯算术切分，跨零点
 * 会话切段归日档；周 / 月档按日序号整除窗口天数归桶（月档 30 天序数窗口，自然月归接线层）。
 * 挂机：时长**严格大于** [idleThresholdMs] 整段剔除，等于阈值不算。跳读：结束章 − 起始章
 * > 1 字数全计跳读桶，不进精读；差 0 / 1 计精读。日均分母为**有阅读的天数**，空档不摊薄。
 * 非法输入一律落 [StatsOutcome] 封闭四态，禁 `null` 兜底、禁静默默认值、禁空白态。
 */
object ReadingStatsAggregator {

    // ---- 判定阈值与窗口常量（集中一处，禁散落魔法数） ----

    /**
     * 一日默认毫秒数（24 小时 × 60 分 × 60 秒 × 1000 毫秒）。依据：纯算术日界的除数；
     * 时区偏移由调用方通过 [anchorMs] 锚点吸收，内核不再做时区换算。
     */
    const val DEFAULT_DAY_MS: Double = 24.0 * 60.0 * 60.0 * 1000.0

    /** 周档窗口天数：7 天为一周序数窗口；不按星期几对齐，纯按日序号整除归桶。 */
    const val DEFAULT_WEEK_DAYS: Int = 7

    /** 月档窗口天数：30 天为一月序数窗口。依据：不引日期库时无法识别自然月大小月，
     *  30 天窗口只作统计分档；真实自然月（28/29/30/31 天）口径归接线层接日历后回填。 */
    const val DEFAULT_MONTH_DAYS: Int = 30

    /**
     * 挂机阈值默认参照（4 小时）：单次会话时长超过它视为挂着没在读。**阈值以调用方入参
     * [idleThresholdMs] 为准**，本常量仅作接线层默认值参照；阈值 ≤ 0 属配置非法，整批拒绝。
     */
    const val DEFAULT_IDLE_THRESHOLD_MS: Double = 4.0 * 60.0 * 60.0 * 1000.0

    /**
     * 单条阅读会话记录（不可变纯数据；判定函数只读它，不就地改字段）。
     * @param sessionId 会话稳定标识（一次打开一书的留痕）；空白非法，去重据此与时间戳复合判定。
     * @param startedAtMs 会话开始时间戳（epoch 毫秒，有限非负）；调用方注入，内核不读时钟。
     * @param endedAtMs 会话结束时间戳（epoch 毫秒，有限非负）；须晚于 [startedAtMs]。
     * @param startChapter 起始章节序号（非负）；本件只做差值比较，章节身份归上层目录口径。
     * @param endChapter 结束章节序号（非负，≥ [startChapter]）；与起始章差值 > 1 判跳读。
     * @param charsRead 本会话阅读字数（W85 字符序列长度口径）；须 ≥ 0，按连续性分精读 / 跳读桶。
     */
    data class SessionEvent(
        val sessionId: String,
        val startedAtMs: Double,
        val endedAtMs: Double,
        val startChapter: Int,
        val endChapter: Int,
        val charsRead: Int,
    )

    /**
     * 被剔除的会话留痕（不可变）：挂机 / 重复上报会话不进统计，但原样保留供回源核对，不静默丢弃。
     * @param sessionId 被剔除会话标识。
     * @param startedAtMs 被剔除会话开始时间戳（原样保留）。
     * @param endedAtMs 被剔除会话结束时间戳（原样保留）。
     * @param reason 剔除原因（挂机超阈 / 重复上报，中文短句，可回源展示）。
     */
    data class DroppedSession(
        val sessionId: String,
        val startedAtMs: Double,
        val endedAtMs: Double,
        val reason: String,
    )

    /**
     * 单个窗口（日 / 周 / 月档之一）的汇总计数（不可变）。
     * @param windowIndex 窗口序号（日 / 周 / 月序号，纯序数，不格式化成日期标签）。
     * @param effectiveMs 窗口内有效时长（毫秒）：挂机剔除后计入汇总的时长。
     * @param closeChars 窗口内精读字数：章节连续会话的字数。
     * @param skippedChars 窗口内跳读字数：章节不连续会话的字数，与精读分列。
     * @param sessionCount 窗口内计入的会话条数（按原始会话计，跨零点不重复计数）。
     */
    data class BucketStats(
        val windowIndex: Int,
        val effectiveMs: Double,
        val closeChars: Int,
        val skippedChars: Int,
        val sessionCount: Int,
    )

    /**
     * 一档（日 / 周 / 月）汇总结果（不可变）：顶层合计 + 分桶明细。
     * @param totalMs 总时长（毫秒）：通过字段校验且未被挂机剔除的会话时长合计，供对照用。
     * @param effectiveMs 有效时长（毫秒）：挂机剔除后计入统计的时长；跨零点切分不改变合计。
     * @param closeChars 精读字数合计（章节连续部分）。
     * @param skippedChars 跳读字数合计（章节不连续部分），不混入精读字数。
     * @param activeDays 有阅读的天数：出现过有效会话的去重日序号个数；日均分母取它。
     * @param avgEffectiveMsPerActiveDay 有效时长日均（毫秒 / 有阅读天）；[activeDays] 为 0 时取 0。
     * @param avgCloseCharsPerActiveDay 精读字数日均（字 / 有阅读天）；[activeDays] 为 0 时取 0。
     * @param streakDays 最长连续阅读天数：相邻日序号差 1 的最长串；无有效会话为 0。
     * @param longestSessionMs 最长单次有效时长（毫秒）：保留会话中的单会话时长最大值。
     * @param buckets 该档分桶明细，按窗口序号升序；日 / 周 / 月三档各自成表。
     */
    data class AggregatedStats(
        val totalMs: Double,
        val effectiveMs: Double,
        val closeChars: Int,
        val skippedChars: Int,
        val activeDays: Int,
        val avgEffectiveMsPerActiveDay: Double,
        val avgCloseCharsPerActiveDay: Double,
        val streakDays: Int,
        val longestSessionMs: Double,
        val buckets: List<BucketStats>,
    )

    /**
     * 统计汇总封闭四态：三档齐全 / 部分剔除后出局部结果 / 事件为空 / 数据不足或非法拒绝，
     * 互斥禁 `null`。
     */
    sealed interface StatsOutcome {

        /**
         * 三档齐全：无会话被剔除，日 / 周 / 月三档汇总全部出齐。
         * @param day 日档汇总（按日序号归桶）。
         * @param week 周档汇总（按 7 天窗口序号归桶）。
         * @param month 月档汇总（按 30 天窗口序号归桶）。
         */
        data class Aggregated(
            val day: AggregatedStats,
            val week: AggregatedStats,
            val month: AggregatedStats,
        ) : StatsOutcome

        /**
         * 部分剔除：有挂机 / 重复上报会话被剔除，仍有有效会话出局部汇总；被剔除会话原样保留
         * 在 [dropped] 供回源核对，不静默丢弃。
         * @param stats 有效会话汇总（此态只出日档分桶；周 / 月档有剔除时不重算，留 B 段复核）。
         * @param dropped 被剔除会话留痕列表（挂机 / 重复上报，按首次出现顺序）。
         * @param reason 局部汇总原因（含剔除数与类型，中文短句，可回源展示）。
         */
        data class PartiallyAggregated(
            val stats: AggregatedStats,
            val dropped: List<DroppedSession>,
            val reason: String,
        ) : StatsOutcome

        /** 事件为空：会话列表 0 条，无任何统计口径可出；原因见 [reason]。 */
        data class Empty(val reason: String) : StatsOutcome

        /** 数据不足 / 输入非法：结束早于开始、时长为 0、挂机阈 ≤ 0、时间戳非有限、章节越界等；不猜默认统计值。 */
        data class InsufficientData(val reason: String) : StatsOutcome
    }

    /**
     * 汇总入口：校验入参与逐条会话 → 重复上报去重 → 挂机剔除 → 跨零点按日界切分 → 分精读 /
     * 跳读桶 → 出日 / 周 / 月三档统计。校验顺序：事件空闸 → 参数闸 → 逐条字段闸（非有限 / 负
     * 时间戳 / 结束早于开始 / 时长 0 / 字数负 / 章节越界）→ 去重 → 挂机剔除 → 切分归桶。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参；同输入两次调用结果一致。
     * @param events 会话记录列表；顺序不限，出口按窗口序号升序。
     * @param idleThresholdMs 挂机阈值（毫秒）：时长严格大于它判挂机；须有限且 > 0。
     * @param anchorMs 本地日界锚点（epoch 毫秒，某自然日 0 点）；须有限。
     * @param dayMs 一日毫秒数；须有限且 > 0，默认 [DEFAULT_DAY_MS]。
     * @param weekDays 周档窗口天数；须 > 0，默认 [DEFAULT_WEEK_DAYS]。
     * @param monthDays 月档窗口天数；须 > 0，默认 [DEFAULT_MONTH_DAYS]。
     */
    fun aggregate(
        events: List<SessionEvent>,
        idleThresholdMs: Double,
        anchorMs: Double,
        dayMs: Double = DEFAULT_DAY_MS,
        weekDays: Int = DEFAULT_WEEK_DAYS,
        monthDays: Int = DEFAULT_MONTH_DAYS,
    ): StatsOutcome {
        // 边界分支一：事件数为 0，无会话可汇总（独立于非法参数，空表与坏参数分态返回）。
        if (events.isEmpty()) {
            return StatsOutcome.Empty("会话事件数为 0，无阅读记录可汇总")
        }

        // 边界分支二：汇总参数非法——挂机阈值非有限 / ≤ 0，日界锚点非有限，日长 / 窗口天数非法。
        if (!idleThresholdMs.isFinite() || idleThresholdMs <= 0.0) {
            return StatsOutcome.InsufficientData(
                "挂机阈值 $idleThresholdMs 非法：须为有限正数（≤ 0 或 NaN / Infinity 不可作挂机上限）",
            )
        }
        if (!anchorMs.isFinite()) {
            return StatsOutcome.InsufficientData("日界锚点 $anchorMs 非有限，纯算术日界不可切分")
        }
        if (!dayMs.isFinite() || dayMs <= 0.0) {
            return StatsOutcome.InsufficientData("一日毫秒数 $dayMs 非法：须为有限正数")
        }
        if (weekDays <= 0 || monthDays <= 0) {
            return StatsOutcome.InsufficientData(
                "窗口天数非法：weekDays=$weekDays, monthDays=$monthDays，均须 > 0",
            )
        }

        // 边界分支三：逐条字段校验；坏数据带定位拒绝，整批不出局部结果。
        events.forEachIndexed { index, event ->
            validateEvent(event)?.let { reason ->
                return StatsOutcome.InsufficientData("第 $index 条会话非法：$reason")
            }
        }

        // 复合键去重：会话标识 + 开始时间戳 + 结束时间戳全等视为同一时段重复上报，保留首次出现。
        val seenKeys = HashSet<String>()
        val retained = mutableListOf<SessionEvent>()
        val duplicates = mutableListOf<DroppedSession>()
        for (event in events) {
            val key = "${event.sessionId}|${event.startedAtMs}|${event.endedAtMs}"
            if (!seenKeys.add(key)) {
                duplicates += DroppedSession(
                    sessionId = event.sessionId,
                    startedAtMs = event.startedAtMs,
                    endedAtMs = event.endedAtMs,
                    reason = "同一时段重复上报（会话标识与起止时间戳全等），按时间戳去重保留首条",
                )
                continue
            }
            retained += event
        }

        // 挂机剔除：时长严格大于阈值整段剔除；等于阈值仍算有效阅读。
        val active = mutableListOf<SessionEvent>()
        val idle = mutableListOf<DroppedSession>()
        for (event in retained) {
            val duration = event.endedAtMs - event.startedAtMs
            if (duration > idleThresholdMs) {
                idle += DroppedSession(
                    sessionId = event.sessionId,
                    startedAtMs = event.startedAtMs,
                    endedAtMs = event.endedAtMs,
                    reason = "挂机超阈：时长 $duration ms > 阈值 $idleThresholdMs ms，整段不计入统计",
                )
            } else {
                active += event
            }
        }

        val dropped = duplicates + idle

        // 全部会话被判剔除：出局部结果，统计口径归零，被剔除留痕不丢。
        if (active.isEmpty()) {
            val zero = zeroStats()
            return StatsOutcome.PartiallyAggregated(
                stats = zero,
                dropped = dropped,
                reason = "全部 ${dropped.size} 条会话被判剔除（重复上报 ${duplicates.size} 条 / 挂机超阈 ${idle.size} 条），无有效阅读可汇总",
            )
        }

        val portions = splitByDay(active, anchorMs, dayMs)
        val dayStats = assembleStats(portions, active, anchorMs, dayMs, tierDays = 1)
        val weekStats = assembleStats(portions, active, anchorMs, dayMs, tierDays = weekDays)
        val monthStats = assembleStats(portions, active, anchorMs, dayMs, tierDays = monthDays)

        return if (dropped.isEmpty()) {
            StatsOutcome.Aggregated(day = dayStats, week = weekStats, month = monthStats)
        } else {
            StatsOutcome.PartiallyAggregated(
                stats = dayStats,
                dropped = dropped,
                reason = "剔除重复上报 ${duplicates.size} 条、挂机超阈 ${idle.size} 条；其余 ${active.size} 条出局部汇总",
            )
        }
    }

    // ---- 内部实现 ----

    /** 单条会话字段校验：合法返回 `null`，非法返回中文原因短句。校验顺序：会话标识空白 →
     * 时间戳有限 → 非负 → 结束晚于开始 → 时长 > 0 → 字数非负 → 章节非负且结束 ≥ 起始。 */
    private fun validateEvent(event: SessionEvent): String? {
        if (event.sessionId.isBlank()) {
            return "会话标识为空，缺会话身份线索"
        }
        if (!event.startedAtMs.isFinite() || !event.endedAtMs.isFinite()) {
            return "时间戳非有限（start=${event.startedAtMs}, end=${event.endedAtMs}），NaN / Infinity 不可作 epoch 毫秒"
        }
        if (event.startedAtMs < 0.0 || event.endedAtMs < 0.0) {
            return "时间戳为负（start=${event.startedAtMs}, end=${event.endedAtMs}），epoch 毫秒口径非法"
        }
        if (event.endedAtMs < event.startedAtMs) {
            return "结束时间 ${event.endedAtMs} 早于开始时间 ${event.startedAtMs}，时段倒置"
        }
        if (event.endedAtMs == event.startedAtMs) {
            return "会话时长为 0（start=${event.startedAtMs}），无阅读时长可统计"
        }
        if (event.charsRead < 0) {
            return "字数 ${event.charsRead} 为负，字数口径非法"
        }
        if (event.startChapter < 0 || event.endChapter < 0) {
            return "章节序号为负（start=${event.startChapter}, end=${event.endChapter}）"
        }
        if (event.endChapter < event.startChapter) {
            return "结束章节 ${event.endChapter} 早于起始章节 ${event.startChapter}，章节倒置"
        }
        return null
    }

    /** 章节是否不连续跳读：结束章 − 起始章 > 1；同章 / 相邻章（差 0、1）算精读。 */
    private fun isChapterJump(event: SessionEvent): Boolean =
        event.endChapter - event.startChapter > 1

    /** 跨零点切分后的日段（不可变）：一段落在一个日序号内，时长与字数按段归桶。 */
    private data class Portion(
        val dayIndex: Int,
        val ms: Double,
        val closeChars: Int,
        val skippedChars: Int,
    )

    /**
     * 把有效会话按日界切成日段：跨零点会话在日界处切开各归所属日序号；字数按段时长占比
     * 分摊，除不尽余数归最后一段，保证字数合计与原始字数一致。
     */
    private fun splitByDay(
        events: List<SessionEvent>,
        anchorMs: Double,
        dayMs: Double,
    ): List<Portion> {
        val portions = mutableListOf<Portion>()
        for (event in events) {
            val sessionMs = event.endedAtMs - event.startedAtMs
            val startDay = dayIndexOf(event.startedAtMs, anchorMs, dayMs)
            val endDay = dayIndexOf(event.endedAtMs, anchorMs, dayMs)
            val jump = isChapterJump(event)
            val baseChars = event.charsRead
            var allocatedChars = 0

            for (day in startDay..endDay) {
                val segStart = max(event.startedAtMs, anchorMs + day * dayMs)
                val segEnd = minOf(event.endedAtMs, anchorMs + (day + 1) * dayMs)
                val segMs = segEnd - segStart
                if (segMs <= 0.0) continue
                val isLast = day == endDay
                val segChars = if (isLast) {
                    baseChars - allocatedChars
                } else {
                    (baseChars * segMs / sessionMs).roundToInt()
                }
                allocatedChars += segChars
                val close = if (jump) 0 else segChars
                val skipped = if (jump) segChars else 0
                portions += Portion(
                    dayIndex = day,
                    ms = segMs,
                    closeChars = close,
                    skippedChars = skipped,
                )
            }
        }
        return portions
    }

    /** 日序号：(时间戳 − 日界锚点) / 一日毫秒数向下取整；纯算术，不调系统日历。 */
    private fun dayIndexOf(timestampMs: Double, anchorMs: Double, dayMs: Double): Int =
        floor((timestampMs - anchorMs) / dayMs).toInt()

    /** 汇总一档：日段按窗口天数归桶，累计时长 / 字数 / 条数，算活跃天数、日均、连续天数、
     * 最长单次。窗口序号 = 日序号整除窗口天数；日档 [tierDays] = 1 时窗口序号即日序号。 */
    private fun assembleStats(
        portions: List<Portion>,
        sessions: List<SessionEvent>,
        anchorMs: Double,
        dayMs: Double,
        tierDays: Int,
    ): AggregatedStats {
        val totalMs = sessions.sumOf { it.endedAtMs - it.startedAtMs }
        val effectiveMs = portions.sumOf { it.ms }
        val closeChars = portions.sumOf { it.closeChars }
        val skippedChars = portions.sumOf { it.skippedChars }
        val activeDays = portions.map { it.dayIndex }.distinct().size
        val longestSessionMs = sessions.maxOf { it.endedAtMs - it.startedAtMs }

        // 桶内会话条数：按会话起始日落入的窗口计一次（跨零点会话在所属窗口只算一条），
        // 周 / 月档不按日段重复计数。
        val counts = sessions.groupBy {
            dayIndexOf(it.startedAtMs, anchorMs, dayMs).floorDiv(tierDays)
        }.mapValues { (_, list) -> list.size }

        val buckets = portions.groupBy { it.dayIndex.floorDiv(tierDays) }
            .map { (windowIndex, list) ->
                BucketStats(
                    windowIndex = windowIndex,
                    effectiveMs = list.sumOf { it.ms },
                    closeChars = list.sumOf { it.closeChars },
                    skippedChars = list.sumOf { it.skippedChars },
                    sessionCount = counts[windowIndex] ?: 0,
                )
            }
            .sortedBy { it.windowIndex }

        return AggregatedStats(
            totalMs = totalMs,
            effectiveMs = effectiveMs,
            closeChars = closeChars,
            skippedChars = skippedChars,
            activeDays = activeDays,
            avgEffectiveMsPerActiveDay = if (activeDays == 0) 0.0 else effectiveMs / activeDays,
            avgCloseCharsPerActiveDay = if (activeDays == 0) 0.0 else closeChars.toDouble() / activeDays,
            streakDays = longestStreak(portions.map { it.dayIndex }.distinct().sorted()),
            longestSessionMs = longestSessionMs,
            buckets = buckets,
        )
    }

    /** 最长连续阅读天数：相邻日序号差 1 计入同一段，差 > 1 断开；单段为 1，空列表为 0。 */
    private fun longestStreak(sortedDays: List<Int>): Int {
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var run = 1
        for (index in 1 until sortedDays.size) {
            run = if (sortedDays[index] - sortedDays[index - 1] == 1) run + 1 else 1
            best = max(best, run)
        }
        return best
    }

    /** 全零口径：有效会话被剔光时出局部结果用，禁默认值兜底之外的猜测统计。 */
    private fun zeroStats(): AggregatedStats = AggregatedStats(
        totalMs = 0.0,
        effectiveMs = 0.0,
        closeChars = 0,
        skippedChars = 0,
        activeDays = 0,
        avgEffectiveMsPerActiveDay = 0.0,
        avgCloseCharsPerActiveDay = 0.0,
        streakDays = 0,
        longestSessionMs = 0.0,
        buckets = emptyList(),
    )
}
