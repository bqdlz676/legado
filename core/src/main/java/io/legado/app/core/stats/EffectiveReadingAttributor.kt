package io.legado.app.core.stats

/** 阅读会话事件类型（纯枚举）。生命周期事件与阅读动作并列在同一状态机消费，预摘平会丢掉先后关系。 */
enum class ReadingEventKind {
    /** 进入前台：阅读页回到前台可见状态。 */
    FOREGROUND,

    /** 退出前台：阅读页退到后台。 */
    BACKGROUND,

    /** 熄屏：屏幕熄灭。 */
    SCREEN_OFF,

    /** 亮屏：屏幕重新点亮。 */
    SCREEN_ON,

    /** 翻页：一次翻页动作，视为有效阅读操作。 */
    PAGE_TURN,

    /** 跳章：跨章跳转；落点到下一次翻页 / 滚动之间的时段按跳读裁剪。 */
    CHAPTER_JUMP,

    /** 滚动：长文内滚动浏览，视为有效阅读操作。 */
    SCROLL,

    /** 退出阅读：会话正常闭合；其后不再计入任何时长。 */
    EXIT_READING,
}

/**
 * 一条会话事件（不可变纯数据；归因函数只读它，不就地改字段）。
 * @param kind 事件类型，见 [ReadingEventKind]
 * @param atMs 事件发生时刻（epoch 毫秒，非负）；调用方注入，内核不读系统时钟
 */
data class ReadingSessionEvent(
    val kind: ReadingEventKind,
    val atMs: Long,
)

/** 被裁时段归属原因（封闭枚举）：有效秒变少必须能按原因分桶回查，不能静默丢进「其他」。 */
enum class TrimReason {
    /** 空闲：前台亮屏，但距最近一次翻页 / 滚动已超过空闲阈值。 */
    IDLE,

    /** 后台：退出前台期间一律不计。 */
    BACKGROUND,

    /** 熄屏：屏幕熄灭期间一律不计。 */
    SCREEN_OFF,

    /** 跳读：跳章落点到下一次翻页 / 滚动之间的时段。 */
    JUMP,

    /** 超长单片裁剪：单个有效区间超过单片上限，截断之后的余量。 */
    OVERSIZE_CAP,
}

/** 被裁时长按原因分桶（不可变）。 */
data class TrimBreakdown(
    val idleMs: Long,
    val backgroundMs: Long,
    val screenOffMs: Long,
    val jumpMs: Long,
    val oversizeCapMs: Long,
) {
    /** 被裁总毫秒数：五桶之和，避免调用侧自行相加漏桶。 */
    val totalMs: Long
        get() = idleMs + backgroundMs + screenOffMs + jumpMs + oversizeCapMs
}

/** 有效区间归属原因；当前只有精读一种，留枚举位供后续细分朗读 / 批注场景。 */
enum class IntervalReason {
    /** 前台亮屏、距最近翻页 / 滚动在空闲阈值内的精读时段。 */
    ACTIVE
}

/**
 * 一段有效阅读区间（不可变）。
 * @param startMs 区间起点毫秒（含）
 * @param endMs 区间终点毫秒（不含）；未闭合尾部只到最后一个事件为止，不凭空延长
 * @param reason 归属原因，见 [IntervalReason]
 */
data class EffectiveInterval(
    val startMs: Long,
    val endMs: Long,
    val reason: IntervalReason,
)

/**
 * 归因结论封闭集合。空序列、单事件、脏时间戳、非法参数各自是一条显式分支；
 * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
 */
sealed interface AttributionVerdict {

    /** 正常态：事件序列可归因，区间与分桶均已产出。 */
    data object Normal : AttributionVerdict

    /** 数据不足态：空序列 / 去重后仅剩一条事件，无法构成任何区间。 */
    data class InsufficientData(val reason: String) : AttributionVerdict

    /** 不可受理态：时间戳为负、阈值 / 上限 / 日界非法；整批中止，不做归因。 */
    data class Rejected(val reason: String) : AttributionVerdict
}

/**
 * 归因入参（不可变）。阈值与上限由调用方注入，内核不自拟默认业务值；常量仅作参照。
 * @param idleThresholdMs 空闲阈值（毫秒）：前台亮屏下距最近翻页 / 滚动在阈值内才算有效；0 表示
 *   只有紧贴动作的零长段可计；负值判不可受理
 * @param singleIntervalCapMs 单片区间上限（毫秒）：单个有效区间超过它按上限截断，余量记超长裁剪；负值判不可受理
 * @param splitAcrossMidnight 是否允许跨零点拆分：true 时有效区间在本地零点边界切开；false 时整段保留
 * @param midnightAnchorMs 本地零点锚点（epoch 毫秒，落在某个本地零点上）；零点边界 = 锚点 + k × [dayMs]
 * @param dayMs 一日毫秒数；非正数判不可受理
 */
data class AttributionParams(
    val idleThresholdMs: Long,
    val singleIntervalCapMs: Long,
    val splitAcrossMidnight: Boolean,
    val midnightAnchorMs: Long = 0L,
    val dayMs: Long = 86_400_000L,
)

/** 归因结果（不可变）；任何分支都不返回 null、不抛运行时异常。 */
data class AttributionResult(
    val verdict: AttributionVerdict,
    val intervals: List<EffectiveInterval>,
    val effectiveMs: Long,
    val effectiveSeconds: Long,
    val trimmedMs: Long,
    val trimmedByReason: TrimBreakdown,
    val duplicateEventCount: Int,
    val hasUnclosedTail: Boolean,
    val sourceEventCount: Int,
)

/**
 * 有效时长归因纯函数内核：把一条阅读会话事件序列归成有效阅读区间、有效秒数、被裁时长及
 * 原因分布，并给出封闭结论与未闭合尾部标记。
 *
 * 〔定位〕只做「事件序列 + 时间戳 → 有效区间 / 裁剪分桶」，纯函数、不读时钟、不落盘、
 * 不碰累计器与目标层；上层周累计、打卡、每日目标达成率各自消费本件产出的干净有效秒。
 *
 * 〔口径冻结〕时间戳为 epoch 毫秒（Long），调用方注入，不引日期库；事件可乱序，先按时间戳
 * 稳定排序、同毫秒沿用输入顺序，同类型同毫秒重复事件去重留痕；前台且最近翻页 / 滚动在阈值内
 * 才算有效，后台熄屏一律不计；相等时间戳区间长度 0 不计有效也不进裁剪桶；未闭合尾部只到最后
 * 一个事件为止，不凭空延长，`hasUnclosedTail` 标 true。
 *
 * 〔与相邻件分工〕EyeRestAdvisor 吃已摘平片段给休息提醒；ReadingPaceEstimator 估字 / 分钟速度；
 * ReadingStatsAggregator 吃整段现成会话做周汇总；DailyGoalRebalancePlanner 是目标层摊还。
 * 四者都不做原始生命周期事件流的区间级归因，与本件不重叠。
 */
object EffectiveReadingAttributor {

    /** 一日默认毫秒数（24 小时 × 60 分 × 60 秒 × 1000 毫秒）；纯算术日界的除数。 */
    const val DEFAULT_DAY_MS: Long = 86_400_000L

    /**
     * 空闲阈值参照（5 分钟）。**以调用方入参为准**，本常量仅作接线层默认值参照。
     * 兜底理由：正常翻页间隔以分钟计，5 分钟无动作大概率已离席；口径比
     * ReadingPaceEstimator.MAX_PAUSE_MS（10 分钟）更严，会话级归因宁可少计不可多计。
     */
    const val DEFAULT_IDLE_THRESHOLD_MS: Long = 5 * 60_000L

    /**
     * 单片区间上限参照（30 分钟）。**以调用方入参为准**。兜底理由：防止会话挂前台数小时
     * 被整段计成精读；余量进超长裁剪桶回查。
     */
    const val DEFAULT_SINGLE_INTERVAL_CAP_MS: Long = 30 * 60_000L

    /** 拒绝原因：时间戳为负。 */
    const val REASON_NEGATIVE_TIMESTAMP: String = "事件时间戳为负"

    /** 拒绝原因：空闲阈值为负。 */
    const val REASON_NEGATIVE_IDLE_THRESHOLD: String = "空闲阈值为负"

    /** 拒绝原因：单片上限为负。 */
    const val REASON_NEGATIVE_CAP: String = "单片区间上限为负"

    /** 拒绝原因：日界毫秒数非正。 */
    const val REASON_INVALID_DAY_MS: String = "一日毫秒数非正"

    /** 数据不足：事件序列为空。 */
    const val REASON_EMPTY_EVENTS: String = "事件序列为空"

    /** 数据不足：去重后仅剩一条事件，无法构成区间。 */
    const val REASON_SINGLE_EVENT: String = "去重后仅剩一条事件，无法构成区间"

    /**
     * 归因入口：校验入参 → 稳定排序去重 → 状态机扫间隔 → 合并有效区间 → 上限截断与零点拆分。
     * @param events 会话事件序列；可乱序、可含重复事件；空 / 单条落数据不足态
     * @param params 阈值、上限与零点拆分口径，见 [AttributionParams]
     */
    fun attribute(events: List<ReadingSessionEvent>, params: AttributionParams): AttributionResult {
        val rejected = validateParams(params) ?: validateTimestamps(events)
        if (rejected != null) {
            return AttributionResult(
                verdict = AttributionVerdict.Rejected(rejected),
                intervals = emptyList(),
                effectiveMs = 0L,
                effectiveSeconds = 0L,
                trimmedMs = 0L,
                trimmedByReason = zeroBreakdown(),
                duplicateEventCount = 0,
                hasUnclosedTail = false,
                sourceEventCount = events.size,
            )
        }

        val sorted = stableSort(events)
        val deduped = dedupe(sorted)
        if (deduped.isEmpty()) {
            return insufficient(REASON_EMPTY_EVENTS, events.size, 0)
        }
        if (deduped.size == 1) {
            return insufficient(REASON_SINGLE_EVENT, events.size, events.size - deduped.size)
        }

        val sweep = sweepIntervals(deduped, params)
        val (intervals, oversizeMs) = mergeAndTrim(sweep.activeGaps, params)
        val effectiveMs = intervals.sumOf { it.endMs - it.startMs }
        val breakdown = TrimBreakdown(
            idleMs = sweep.idleMs,
            backgroundMs = sweep.backgroundMs,
            screenOffMs = sweep.screenOffMs,
            jumpMs = sweep.jumpMs,
            oversizeCapMs = oversizeMs,
        )
        val closed = deduped.last().kind == ReadingEventKind.EXIT_READING

        return AttributionResult(
            verdict = AttributionVerdict.Normal,
            intervals = intervals,
            effectiveMs = effectiveMs,
            effectiveSeconds = effectiveMs / 1000L,
            trimmedMs = breakdown.totalMs,
            trimmedByReason = breakdown,
            duplicateEventCount = events.size - deduped.size,
            hasUnclosedTail = !closed,
            sourceEventCount = events.size,
        )
    }

    /** 全零分桶：拒绝 / 不足分支共用，避免五处重复写 0。 */
    private fun zeroBreakdown() = TrimBreakdown(0L, 0L, 0L, 0L, 0L)

    /** 参数校验：返回拒绝原因；合法返回 null。 */
    private fun validateParams(params: AttributionParams): String? {
        if (params.idleThresholdMs < 0) return REASON_NEGATIVE_IDLE_THRESHOLD
        if (params.singleIntervalCapMs < 0) return REASON_NEGATIVE_CAP
        if (params.dayMs <= 0) return REASON_INVALID_DAY_MS
        return null
    }

    /** 时间戳校验：任一事件为负即拒绝；合法返回 null。 */
    private fun validateTimestamps(events: List<ReadingSessionEvent>): String? {
        for (event in events) {
            if (event.atMs < 0) return REASON_NEGATIVE_TIMESTAMP
        }
        return null
    }

    /** 稳定排序：先按时间戳升序，同毫秒沿用输入下标顺序。 */
    private fun stableSort(events: List<ReadingSessionEvent>): List<ReadingSessionEvent> = events
        .withIndex()
        .sortedWith(compareBy({ it.value.atMs }, { it.index }))
        .map { it.value }

    /** 相邻同类型同毫秒事件去重，保留首现；重复条数由调用侧按前后长度差留痕。 */
    private fun dedupe(events: List<ReadingSessionEvent>): List<ReadingSessionEvent> {
        val out = mutableListOf<ReadingSessionEvent>()
        for (event in events) {
            val last = out.lastOrNull()
            if (last == null || last.kind != event.kind || last.atMs != event.atMs) {
                out += event
            }
        }
        return out
    }

    /** 扫间隔中间产物：有效候选间隙 + 四桶裁剪毫秒；超长余量在合并阶段单独记账。 */
    private class SweepResult(
        val activeGaps: MutableList<TimeGap> = mutableListOf(),
        var idleMs: Long = 0L,
        var backgroundMs: Long = 0L,
        var screenOffMs: Long = 0L,
        var jumpMs: Long = 0L,
    )

    /** 一段候选间隙（起点含、终点不含）。 */
    private data class TimeGap(val startMs: Long, val endMs: Long)

    /** 事件后的可变状态快照；数据类回写，避免循环内多变量交叉赋值出错。 */
    private data class MachineState(
        val foreground: Boolean,
        val screenOn: Boolean,
        val lastActiveAt: Long?,
        val inJump: Boolean,
    )

    /** 状态机：逐段消费相邻事件，按事件后的状态把间隙归入有效候选或裁剪桶。 */
    private fun sweepIntervals(
        events: List<ReadingSessionEvent>,
        params: AttributionParams,
    ): SweepResult {
        val result = SweepResult()
        var state = MachineState(foreground = false, screenOn = true, lastActiveAt = null, inJump = false)

        for (i in 0 until events.size - 1) {
            val cur = events[i]
            val next = events[i + 1]
            state = applyEvent(cur, state)
            val gapMs = next.atMs - cur.atMs
            if (gapMs <= 0L) continue // 相等 / 回退间隙长度为 0：不计有效也不计裁剪

            when (classify(state, next.atMs, params.idleThresholdMs)) {
                TrimReason.IDLE -> result.idleMs += gapMs
                TrimReason.BACKGROUND -> result.backgroundMs += gapMs
                TrimReason.SCREEN_OFF -> result.screenOffMs += gapMs
                TrimReason.JUMP -> result.jumpMs += gapMs
                // 超长单片裁剪在 mergeAndTrim 阶段单独记账；扫间隔阶段不产生 OVERSIZE_CAP 原因。
                TrimReason.OVERSIZE_CAP -> Unit
                null -> result.activeGaps += TimeGap(cur.atMs, next.atMs)
            }
        }
        return result
    }

    /** 应用当前事件到状态机；动作类事件顺带把前台拉回可见、刷新最近操作时刻。 */
    private fun applyEvent(event: ReadingSessionEvent, state: MachineState): MachineState = when (event.kind) {
        ReadingEventKind.FOREGROUND -> state.copy(foreground = true)
        // 退后台 / 熄屏 / 退出阅读：清空最近操作时刻与跳读标记，避免陈旧 active 时刻
        // 跨过后台 / 熄屏段泄漏到重入后的首个间隙，把不可计时段误判为有效。
        ReadingEventKind.BACKGROUND -> state.copy(foreground = false, lastActiveAt = null, inJump = false)
        ReadingEventKind.SCREEN_OFF -> state.copy(screenOn = false, lastActiveAt = null, inJump = false)
        ReadingEventKind.SCREEN_ON -> state.copy(screenOn = true)
        ReadingEventKind.PAGE_TURN -> state.copy(foreground = true, screenOn = true, lastActiveAt = event.atMs, inJump = false)
        ReadingEventKind.SCROLL -> state.copy(foreground = true, screenOn = true, lastActiveAt = event.atMs, inJump = false)
        ReadingEventKind.CHAPTER_JUMP -> state.copy(foreground = true, screenOn = true, inJump = true)
        ReadingEventKind.EXIT_READING -> state.copy(
            foreground = false, screenOn = false, lastActiveAt = null, inJump = false,
        )
    }

    /**
     * 间隙分类优先级：熄屏 > 后台 > 跳读 > 空闲 > 有效。熄屏后台是硬性不可计先判；
     * 跳读是章节掠过先于空闲；最后才看距最近操作是否在阈值内。
     */
    private fun classify(
        state: MachineState,
        nextAtMs: Long,
        idleThresholdMs: Long,
    ): TrimReason? {
        if (!state.screenOn) return TrimReason.SCREEN_OFF
        if (!state.foreground) return TrimReason.BACKGROUND
        if (state.inJump) return TrimReason.JUMP
        if (state.lastActiveAt == null) return TrimReason.IDLE
        if (nextAtMs - state.lastActiveAt > idleThresholdMs) return TrimReason.IDLE
        return null
    }

    /**
     * 合并相邻有效间隙 → 单片上限截断 → 零点拆分；零长段不进输出。
     * @return 有效区间列表 + 超长单片裁剪余量毫秒
     */
    private fun mergeAndTrim(
        activeGaps: List<TimeGap>,
        params: AttributionParams,
    ): Pair<List<EffectiveInterval>, Long> {
        val merged = mutableListOf<MutableList<Long>>()
        for (gap in activeGaps) {
            val last = merged.lastOrNull()
            if (last != null && last[1] == gap.startMs) {
                last[1] = gap.endMs
            } else {
                merged.add(mutableListOf(gap.startMs, gap.endMs))
            }
        }

        val out = mutableListOf<EffectiveInterval>()
        var oversizeMs = 0L
        for (piece in merged) {
            var start = piece[0]
            var end = piece[1]
            if (end - start > params.singleIntervalCapMs) {
                oversizeMs += (end - start) - params.singleIntervalCapMs
                end = start + params.singleIntervalCapMs
            }
            val segments = if (params.splitAcrossMidnight) {
                splitAtMidnight(start, end, params.midnightAnchorMs, params.dayMs)
            } else {
                listOf(start to end)
            }
            for ((segStart, segEnd) in segments) {
                if (segEnd > segStart) {
                    out += EffectiveInterval(segStart, segEnd, IntervalReason.ACTIVE)
                }
            }
        }
        return out to oversizeMs
    }

    /** 零点拆分：跨本地零点的区间按锚点 + k × 日界切成多段；不跨零点原样返回。纯算术，不引日期库。 */
    private fun splitAtMidnight(
        start: Long,
        end: Long,
        anchorMs: Long,
        dayMs: Long,
    ): List<Pair<Long, Long>> {
        if (end <= start) return emptyList()
        val firstBoundary = firstBoundaryAfter(start, anchorMs, dayMs)
        if (firstBoundary >= end) return listOf(start to end)
        val segments = mutableListOf<Pair<Long, Long>>()
        var cursor = start
        var boundary = firstBoundary
        while (boundary < end) {
            segments += cursor to boundary
            cursor = boundary
            boundary += dayMs
        }
        segments += cursor to end
        return segments
    }

    /** 找严格晚于 [startMs] 的第一个零点边界；锚点之前的边界用向下取整回推。 */
    private fun firstBoundaryAfter(startMs: Long, anchorMs: Long, dayMs: Long): Long {
        val k = (startMs - anchorMs).floorDiv(dayMs) + 1
        return anchorMs + k * dayMs
    }

    /** 整数向下取整除法：Kotlin `/` 对负数向零取整，日界回推必须向下取整。 */
    private fun floorDiv(a: Long, b: Long): Long {
        val q = a / b
        val r = a % b
        return if (r != 0L && (a < 0L) != (b < 0L)) q - 1L else q
    }

    /** 数据不足分支的统一结果装配；会话无法证明闭合，尾部标记按未闭合处理。 */
    private fun insufficient(
        reason: String,
        sourceCount: Int,
        duplicateCount: Int,
    ): AttributionResult = AttributionResult(
        verdict = AttributionVerdict.InsufficientData(reason),
        intervals = emptyList(),
        effectiveMs = 0L,
        effectiveSeconds = 0L,
        trimmedMs = 0L,
        trimmedByReason = zeroBreakdown(),
        duplicateEventCount = duplicateCount,
        hasUnclosedTail = true,
        sourceEventCount = sourceCount,
    )
}
