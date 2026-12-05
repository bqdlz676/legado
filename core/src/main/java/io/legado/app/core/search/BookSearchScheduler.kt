package io.legado.app.core.search

/**
 * 全书检索「分批执行调度与中断续搜裁决」纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：三千章的书点下搜索，先搜哪几章、每批多少章、命中到首屏阈值先上屏还是等全量、
 * 切走 / 改词 / 内存告急时怎么中断且下次接着搜，此前无人裁决。本件只做执行调度：吃章节总数 +
 * 进度游标 + 批次参数 + 已收命中 + 中断信号，吐出本批章节序列、部分结果口径、断点字段、完成度与剩余批次；不读正文、不匹配、不排序。
 *
 * 〔分工边界〕条目召回排序归 [SearchRecallRanker]，索引分片归
 * [io.legado.app.core.index.BodyIndexPlanner]；本件不碰词面归一与索引构建。
 *
 * 〔规章口径〕① 正向扫到书尾再回绕书首补搜至起点前一章，回绕段打 [BatchPriority.WRAP]，不漏章
 * 不重扫起点；② 改词时旧游标作废、新游标回当前章、命中清零，新旧指纹不混用；③ 达上限提前收敛，
 * 标 converged（已收敛未全量），不冒充全量完成；④ 可续断点三要素＝下一待搜章号 + 已收命中条数 +
 * 关键词指纹，缺一项判不可续；⑤ 批次不得为 0，内存告急减半留痕，批次大于总章数夹持留痕。
 *
 * 〔边界口径〕总章数 0 / 1、游标越界、批次 0 或超总章、上限 0、三千章、连续中断十次、指纹
 * 变化、上限已达仍继续，全部走 sealed 显式分支；禁抛异常、禁 `null` 兜底、禁静默降级。
 * 〔确定性〕纯函数：同输入两次调用逐字段一致；不读正文 / 网络 / 时钟；无内部可变状态。
 */
object BookSearchScheduler {
    /** 默认每批章数。兜底：规格未给分批粒度；三千章按 20 章/批约 150 批，单批扫描量在低端机可控（参照切片-08 流式逐行口径）。 */
    const val DEFAULT_BATCH_CHAPTERS: Int = 20

    /** 默认首屏出结果阈值（条）。兜底：切片-13:7 只要求「输入时渐显结果列表」未给条数，取一屏可容纳候选 8 条。 */
    const val DEFAULT_FIRST_SCREEN_THRESHOLD: Int = 8

    /** 单轮最多排批次数。兜底：一轮一批，节拍由上层翻页 / 输入节奏驱动；规格未点名。 */
    const val DEFAULT_BATCHES_PER_TURN: Int = 1

    /** 连续中断熔断次数：达到后不再按批挂起，须上层整轮重排。兜底：十次抖动后批次状态不可信。 */
    const val MAX_INTERRUPT_STREAK: Int = 10

    /** 内存告急批次减半除数；减半后至少留 1 章，不退化成空批。 */
    private const val MEMORY_HALVE_DIVISOR: Int = 2

    /**
     * 调度入口：把一轮检索进度裁决成本批章节序列 + 中断 / 续搜 / 收敛结论。
     * @return [SearchScheduleVerdict] 五态：正常 / 已完成 / 被打断可续 / 数据不足 / 不可受理
     */
    fun plan(request: SearchScheduleRequest): SearchScheduleVerdict {
        // 1. 配置与坏数据硬校验：非法配置显式拒绝，不夹取兜底。
        if (request.totalChapters <= 0) {
            return SearchScheduleVerdict.InsufficientData("总章数为 ${request.totalChapters}：无章可搜")
        }
        if (request.batchSize <= 0) {
            return SearchScheduleVerdict.InsufficientData("每批章数为 ${request.batchSize}：批次章数不得为 0")
        }
        if (request.hitLimit <= 0) {
            return SearchScheduleVerdict.InsufficientData("命中上限为 ${request.hitLimit}：上限须 > 0")
        }
        if (request.hitCount < 0) {
            return SearchScheduleVerdict.Rejected("已收命中条数为负：hitCount=${request.hitCount}，断点数据损坏")
        }
        if (request.firstScreenThreshold < 0) {
            return SearchScheduleVerdict.Rejected("首屏阈值为负：firstScreenThreshold=${request.firstScreenThreshold}")
        }
        if (request.batchesPerTurn <= 0) {
            return SearchScheduleVerdict.Rejected("单轮批次数为 0：batchesPerTurn=${request.batchesPerTurn}")
        }
        if (request.interruptStreak >= MAX_INTERRUPT_STREAK) {
            return SearchScheduleVerdict.Rejected("连续中断 ${request.interruptStreak} 次，达熔断上限 $MAX_INTERRUPT_STREAK，须整轮重排")
        }
        if (request.currentChapter < 0 || request.currentChapter >= request.totalChapters) {
            return SearchScheduleVerdict.InsufficientData(
                "当前阅读章越界：currentChapter=${request.currentChapter}，总章数 ${request.totalChapters}",
            )
        }

        val total = request.totalChapters
        val fingerprintMismatch = request.savedFingerprint != null &&
            request.savedFingerprint != request.queryFingerprint
        val queryChanged = request.interruption == InterruptionSignal.QUERY_CHANGED || fingerprintMismatch

        // 2. 起点 / 游标 / 命中归一：改词或指纹不一致 → 旧游标作废，全新起搜，命中清零。
        val origin: Int
        var cursor: Int
        var wrapped: Boolean
        var hits: Int
        val oldCursorInvalidated: Boolean
        if (queryChanged) {
            origin = request.currentChapter
            cursor = request.currentChapter
            wrapped = false
            hits = 0
            oldCursorInvalidated = true
        } else {
            origin = request.originChapter?.takeIf { it in 0 until total } ?: request.currentChapter
            cursor = request.cursor
            wrapped = request.resumedWrapped
            hits = request.hitCount
            oldCursorInvalidated = false
        }

        // 3. 游标越界：全新起搜时旧值直接覆盖；续搜越界判不可续，不静默夹取。
        if (cursor < 0 || cursor >= total) {
            if (!queryChanged) {
                return SearchScheduleVerdict.Rejected("续搜游标越界：cursor=$cursor，总章数 $total；断点不可用，须重新起搜")
            }
            cursor = request.currentChapter
        }

        // 4. 剩余章节：正向段 cursor..尾 + 0..起点前一章；回绕段 cursor..起点前一章。
        val remainingChapters = when {
            wrapped && cursor == origin -> 0
            cursor > origin -> total - cursor + origin
            cursor < origin -> origin - cursor
            else -> total
        }

        // 5. 全量完成：绕回起点且经历过回绕，无剩余章。
        if (remainingChapters <= 0) {
            return SearchScheduleVerdict.Completed(
                completedOutcome(request, origin, origin, wrapped, hits, oldCursorInvalidated),
            )
        }

        // 6. 命中收敛：达上限提前收束，标「已收敛未全量」，本轮不再排新批。
        val memoryLow = request.interruption == InterruptionSignal.MEMORY_LOW
        val converged = hits >= request.hitLimit
        if (converged) {
            val breakpoint = buildBreakpoint(cursor, hits, request.queryFingerprint, origin, wrapped)
            return SearchScheduleVerdict.Normal(
                ScheduleOutcome(
                    batches = emptyList(),
                    batchCount = 0,
                    showPartialNow = true,
                    thresholdMet = hits >= request.firstScreenThreshold,
                    nextCursor = cursor,
                    breakpoint = breakpoint,
                    completedAll = false,
                    remainingBatches = ceilBatches(remainingChapters, effectiveBatch(request, total)),
                    converged = true,
                    wrapped = wrapped,
                    batchSizeHalved = memoryLow,
                    batchClamped = request.batchSize > total,
                    oldCursorInvalidated = oldCursorInvalidated,
                    streak = request.interruptStreak,
                ),
            )
        }

        // 7. 中断裁决：用户切走且不允许后台 → 当场挂起交断点；允许后台则本轮照常排批。
        val interruptedNow = request.interruption == InterruptionSignal.USER_LEFT && !request.allowBackground
        if (interruptedNow) {
            val breakpoint = buildBreakpoint(cursor, hits, request.queryFingerprint, origin, wrapped)
            if (!breakpointResumable(breakpoint, total)) {
                return SearchScheduleVerdict.Rejected("断点续搜字段不全：缺章号 / 命中条数 / 关键词指纹任一项，不可续")
            }
            return SearchScheduleVerdict.InterruptedResumable(
                ScheduleOutcome(
                    batches = emptyList(),
                    batchCount = 0,
                    showPartialNow = hits > 0,
                    thresholdMet = hits >= request.firstScreenThreshold,
                    nextCursor = cursor,
                    breakpoint = breakpoint,
                    completedAll = false,
                    remainingBatches = ceilBatches(remainingChapters, effectiveBatch(request, total)),
                    converged = false,
                    wrapped = wrapped,
                    batchSizeHalved = false,
                    batchClamped = false,
                    oldCursorInvalidated = oldCursorInvalidated,
                    streak = request.interruptStreak,
                ),
                breakpoint,
            )
        }

        // 8. 批次参数：内存告急减半留痕；大于总章数夹持到总章留痕。
        val effective = effectiveBatch(request, total)
        val batchHalved = memoryLow && effective < request.batchSize
        val batchClamped = request.batchSize > total

        // 9. 生成本轮章节序列：正向段到书尾接回绕段；序列有序、不重不漏。
        val sequence = buildSequence(cursor, origin, total)
        val turnSlots = effective * request.batchesPerTurn
        val consumed = minOf(sequence.size, turnSlots)
        val batches = splitBatches(sequence, effective, origin, request.batchesPerTurn)
        val nextWrapped = wrapped || batches.any { it.priority == BatchPriority.WRAP }
        // 改词 / 指纹不一致作废旧游标后，新游标回当前章（起点），不按本轮批次推进。
        val nextCursor = when {
            oldCursorInvalidated -> origin
            consumed >= sequence.size -> origin
            else -> sequence[consumed]
        }
        val remainingAfter = maxOf(0, sequence.size - consumed)
        val remainingBatches = ceilBatches(remainingAfter, effective)
        val thresholdMet = hits >= request.firstScreenThreshold
        val showPartialNow = thresholdMet || (interruptedNow && hits > 0)

        // 本轮把剩余序列扫完：直接落完成态，不再排下一轮空转。
        if (consumed >= sequence.size) {
            return SearchScheduleVerdict.Completed(
                ScheduleOutcome(
                    batches = batches,
                    batchCount = batches.size,
                    showPartialNow = showPartialNow,
                    thresholdMet = thresholdMet,
                    nextCursor = nextCursor,
                    breakpoint = null,
                    completedAll = true,
                    remainingBatches = 0,
                    converged = false,
                    wrapped = nextWrapped,
                    batchSizeHalved = batchHalved,
                    batchClamped = batchClamped,
                    oldCursorInvalidated = oldCursorInvalidated,
                    streak = request.interruptStreak,
                ),
            )
        }

        val breakpoint = buildBreakpoint(nextCursor, hits, request.queryFingerprint, origin, nextWrapped)
        return SearchScheduleVerdict.Normal(
            ScheduleOutcome(
                batches = batches,
                batchCount = batches.size,
                showPartialNow = showPartialNow,
                thresholdMet = thresholdMet,
                nextCursor = nextCursor,
                breakpoint = breakpoint,
                completedAll = false,
                remainingBatches = remainingBatches,
                converged = false,
                wrapped = nextWrapped,
                batchSizeHalved = batchHalved,
                batchClamped = batchClamped,
                oldCursorInvalidated = oldCursorInvalidated,
                streak = request.interruptStreak,
            ),
        )
    }

    /** 有效批次章数：内存告急减半（至少 1 章）；大于总章数夹持到总章数。 */
    private fun effectiveBatch(request: SearchScheduleRequest, total: Int): Int {
        val halved = if (request.interruption == InterruptionSignal.MEMORY_LOW) {
            maxOf(1, request.batchSize / MEMORY_HALVE_DIVISOR)
        } else {
            request.batchSize
        }
        return minOf(halved, total)
    }

    /** 章节扫描序列：cursor 不小于起点走「正向段 + 回绕段」；回绕段只走到起点前一章。 */
    private fun buildSequence(cursor: Int, origin: Int, total: Int): List<Int> {
        return if (cursor >= origin) {
            (cursor until total).toList() + (0 until origin).toList()
        } else {
            (cursor until origin).toList()
        }
    }

    /** 序列按批切块；跨书尾边界的同一批拆成正向 / 回绕两条，优先级分别打标；只保留前 [maxChunks] 个逻辑批。 */
    private fun splitBatches(
        sequence: List<Int>,
        effective: Int,
        origin: Int,
        maxChunks: Int,
    ): List<ChapterBatch> {
        val result = mutableListOf<ChapterBatch>()
        var index = 0
        var chunks = 0
        while (index < sequence.size && chunks < maxChunks) {
            val end = minOf(index + effective, sequence.size)
            val chunk = sequence.subList(index, end)
            val forward = chunk.filter { it >= origin }
            val wrap = chunk.filter { it < origin }
            if (forward.isNotEmpty()) {
                result += ChapterBatch(forward.first(), forward.last(), BatchPriority.FORWARD, forward)
            }
            if (wrap.isNotEmpty()) {
                result += ChapterBatch(wrap.first(), wrap.last(), BatchPriority.WRAP, wrap)
            }
            index = end
            chunks++
        }
        return result
    }

    /** 剩余批次数：向上取整；有效批次至少 1 章，除零不发生。 */
    private fun ceilBatches(remaining: Int, effective: Int): Int {
        if (remaining <= 0) return 0
        val step = maxOf(1, effective)
        return (remaining + step - 1) / step
    }

    /** 断点构造：三要素随断点一并带出，可续性由调用前校验。 */
    private fun buildBreakpoint(
        nextChapter: Int,
        collectedHits: Int,
        queryFingerprint: String,
        originChapter: Int,
        wrapped: Boolean,
    ): SearchBreakpoint = SearchBreakpoint(nextChapter, collectedHits, queryFingerprint, originChapter, wrapped)

    /** 可续判定：章号在界内、命中条数非负、指纹非空；缺任一项判不可续。 */
    private fun breakpointResumable(breakpoint: SearchBreakpoint, total: Int): Boolean {
        return breakpoint.nextChapter in 0 until total &&
            breakpoint.collectedHits >= 0 &&
            breakpoint.queryFingerprint.isNotBlank() &&
            breakpoint.originChapter in 0 until total
    }

    /** 全量完成态结论：无剩余批次、无新批、断点清空。 */
    private fun completedOutcome(
        request: SearchScheduleRequest,
        origin: Int,
        nextCursor: Int,
        wrapped: Boolean,
        hits: Int,
        oldInvalidated: Boolean,
    ): ScheduleOutcome = ScheduleOutcome(
        batches = emptyList(),
        batchCount = 0,
        showPartialNow = hits > 0,
        thresholdMet = hits >= request.firstScreenThreshold,
        nextCursor = nextCursor,
        breakpoint = null,
        completedAll = true,
        remainingBatches = 0,
        converged = false,
        wrapped = wrapped,
        batchSizeHalved = false,
        batchClamped = false,
        oldCursorInvalidated = oldInvalidated,
        streak = request.interruptStreak,
    )
}

/**
 * 调度请求（纯数据，不含存储 / 网络 / 平台类型）。
 *
 * @param totalChapters 全书总章数；下标口径 0..totalChapters-1
 * @param currentChapter 当前阅读章；全新起搜时作为本轮起点
 * @param cursor 下一待搜章号；续搜由断点带回
 * @param batchSize 每批章数；不得为 0
 * @param hitCount 本轮已收命中条数；负值属坏数据
 * @param hitLimit 命中上限；达上限提前收敛，上限须 > 0
 * @param allowBackground 用户切走后是否允许后台继续检索
 * @param interruption 中断信号：无 / 用户切走 / 关键词变更 / 内存告急
 * @param lastBatchStart 上次未完成批次的起点；仅作留痕，调度以 cursor 为准
 * @param queryFingerprint 本轮关键词指纹；断点三要素之一
 * @param savedFingerprint 上次断点保存的关键词指纹；与现指纹不一致即判改词
 * @param originChapter 本轮检索起点；续搜由断点带回，缺省取 currentChapter
 * @param resumedWrapped 续搜时是否已走过回绕段；完成判定用
 * @param firstScreenThreshold 首屏出结果阈值（条）；达到即可先上屏部分结果
 * @param batchesPerTurn 单轮最多排批次数；兜底一轮一批
 * @param interruptStreak 连续中断次数；达熔断上限不再挂起
 */
data class SearchScheduleRequest(
    val totalChapters: Int,
    val currentChapter: Int,
    val cursor: Int,
    val batchSize: Int,
    val hitCount: Int,
    val hitLimit: Int,
    val allowBackground: Boolean,
    val interruption: InterruptionSignal,
    val lastBatchStart: Int?,
    val queryFingerprint: String,
    val savedFingerprint: String? = null,
    val originChapter: Int? = null,
    val resumedWrapped: Boolean = false,
    val firstScreenThreshold: Int = BookSearchScheduler.DEFAULT_FIRST_SCREEN_THRESHOLD,
    val batchesPerTurn: Int = BookSearchScheduler.DEFAULT_BATCHES_PER_TURN,
    val interruptStreak: Int = 0,
)

/** 中断信号封闭枚举；新增信号必须同步更新调度分支与单测覆盖。 */
enum class InterruptionSignal {
    /** 无中断：本轮照常排批。 */
    NONE,
    /** 用户切走：是否挂起取决于 allowBackground。 */
    USER_LEFT,
    /** 关键词变更：旧游标作废，全新起搜。 */
    QUERY_CHANGED,
    /** 内存告急：批次减半留痕，其余口径不变。 */
    MEMORY_LOW,
}

/** 批次扫描优先级：正向段先扫，回绕段补搜；回绕段显式标记，便于上层区分进度。 */
enum class BatchPriority(val wire: String) {
    /** 起点之后的正向章节。 */
    FORWARD("正向"),
    /** 绕到书首后的补搜章节。 */
    WRAP("回绕"),
}

/**
 * 一批待搜章节：起止章号 + 有序章号序列 + 优先级。
 * @param chapters 本批有序章号，连续不跳号
 */
data class ChapterBatch(
    val start: Int,
    val end: Int,
    val priority: BatchPriority,
    val chapters: List<Int>,
)

/**
 * 断点续搜最小字段：下一待搜章号 + 已收命中条数 + 关键词指纹；另带回起点与回绕标记供完成判定。
 * @param wrapped 是否已走过回绕段
 */
data class SearchBreakpoint(
    val nextChapter: Int,
    val collectedHits: Int,
    val queryFingerprint: String,
    val originChapter: Int,
    val wrapped: Boolean,
)

/** 一轮调度结论（sealed 五态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。 */
sealed interface SearchScheduleVerdict {

    /** 正常态：本轮批次已排出，可继续调度。 */
    data class Normal(val outcome: ScheduleOutcome) : SearchScheduleVerdict

    /** 已完成态：全量章节扫完，无剩余批次。 */
    data class Completed(val outcome: ScheduleOutcome) : SearchScheduleVerdict

    /** 被打断可续态：挂起时断点三要素齐全，下次可接着搜。 */
    data class InterruptedResumable(
        val outcome: ScheduleOutcome,
        val breakpoint: SearchBreakpoint,
    ) : SearchScheduleVerdict

    /** 数据不足态：总章数 / 批次 / 上限等配置或基础数据不成立，无法起搜。 */
    data class InsufficientData(val reason: String) : SearchScheduleVerdict

    /** 不可受理态：断点损坏 / 字段不全 / 指纹不可混 / 熔断，须上层整轮重排。 */
    data class Rejected(val reason: String) : SearchScheduleVerdict
}

/**
 * 一轮调度的产出面：批次序列、首屏口径、游标推进、断点、完成度与剩余批次估算。
 * @param breakpoint 断点续搜字段；完成态为 `null`
 * @param remainingBatches 预计剩余批次数（按有效批次向上取整）
 * @param converged 命中达上限提前收敛（已收敛未全量）
 * @param batchSizeHalved 内存告急批次是否减半留痕
 * @param batchClamped 批次是否因大于总章数被夹持
 * @param oldCursorInvalidated 旧游标是否因改词 / 指纹不一致作废
 * @param streak 连续中断次数随结论带回，供熔断累计
 */
data class ScheduleOutcome(
    val batches: List<ChapterBatch>,
    val batchCount: Int,
    val showPartialNow: Boolean,
    val thresholdMet: Boolean,
    val nextCursor: Int,
    val breakpoint: SearchBreakpoint?,
    val completedAll: Boolean,
    val remainingBatches: Int,
    val converged: Boolean,
    val wrapped: Boolean,
    val batchSizeHalved: Boolean,
    val batchClamped: Boolean,
    val oldCursorInvalidated: Boolean,
    val streak: Int,
)
