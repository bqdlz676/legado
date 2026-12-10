package io.legado.app.ui.download

import kotlin.math.roundToLong

/**
 * 下载并发槽位 + 失败退避纯函数规划器（状态机迁移内核，零线程、零全局状态、零平台依赖）。
 *
 * 为什么归本件：名额判定、入队 / 出队补位、失败次数计数、指数退避与封顶夹取、耗尽收口
 * 都是纯规则，可在纯 JVM 下单测；真正的协程调度 / 线程池 / 网络 IO / 磁盘写归接线层，
 * 本件只产出「下一批谁出队、谁退避、谁收口」的方案快照。
 *
 * 〔纯度承诺〕不读系统时钟、不引 `Random`、不抛运行时异常、不就地改动入参；同一输入两次
 * 迁移结果逐项一致（幂等）。时基一律由事件 / 入参注入（`nowMs`），抖动因子一律由入参
 * （`jitterUnit`）注入；测试缝固定 0.0 / 1.0 即可钉住抖动上下界的精确值。
 *
 * 〔分域边界〕本件只管槽位与退避数值规划：不碰下载执行（归 `service/DownloadService`）、
 * 不碰文件管理（归 `ui/file`）、不碰备份分卷（归 `core/backup`）、不碰 RSS 抓取
 * （归 `ui/rss`）。各域同义机器各自独立，禁止在本件内复用其台账。
 */
object DownloadQueuePlanner {

    /**
     * 建机入口：守卫闸先校验槽位 / 队列 / 退避配置；全过返回空台账初始态，任一非法落拒绝态。
     *
     * @param config 退避配置（基数 / 封顶 / 倍率 / 次数 / 抖动占比）
     * @param maxSlots 并发槽位上限（≤ 0 整批拒绝，不静默夹取默认值）
     * @param maxQueued 等待队列上限（≤ 0 整批拒绝，不静默夹取默认值）
     * @return 空闲初始态 / 拒绝态之一
     */
    fun create(
        config: DownloadBackoffConfig = DownloadBackoffConfig.defaults(),
        maxSlots: Int = DownloadQueueLimits.DEFAULT_MAX_SLOTS,
        maxQueued: Int = DownloadQueueLimits.DEFAULT_MAX_QUEUED,
    ): DownloadQueueState {
        validate(maxSlots, maxQueued, config)?.let { return it }
        return DownloadQueueState.Idle(
            inFlight = emptyList(),
            waiting = emptyList(),
            parked = emptyList(),
        )
    }

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态（拒绝态为终态，后续事件原样吸收）
     * @param event 入队 / 成功 / 失败 / 到点扫描 / 取队事件
     * @param nowMs 当前时刻（epoch 毫秒；失败退避与到点扫描共用，调用方注入）
     * @param jitterUnit 抖动随机单位（约定 [0.0, 1.0)；越界由算术侧夹取，端口自身不校验）
     * @param config 退避配置；默认回源 [DownloadBackoffConfig.defaults]
     * @param maxSlots 并发槽位上限；默认回源 [DownloadQueueLimits.DEFAULT_MAX_SLOTS]
     * @param maxQueued 等待队列上限；默认回源 [DownloadQueueLimits.DEFAULT_MAX_QUEUED]
     * @return 迁移后的状态；拒绝分支带细分码与可展示原因
     */
    fun reduce(
        state: DownloadQueueState,
        event: DownloadQueueEvent,
        nowMs: Long,
        jitterUnit: Double,
        config: DownloadBackoffConfig = DownloadBackoffConfig.defaults(),
        maxSlots: Int = DownloadQueueLimits.DEFAULT_MAX_SLOTS,
        maxQueued: Int = DownloadQueueLimits.DEFAULT_MAX_QUEUED,
    ): DownloadQueueState {
        if (state is DownloadQueueState.Rejected) return state
        validate(maxSlots, maxQueued, config)?.let { return it }
        return when (event) {
            is DownloadQueueEvent.Enqueue -> onEnqueue(state, event.task, maxSlots, maxQueued)
            is DownloadQueueEvent.Succeed -> onSucceed(state, event.taskId, maxSlots)
            is DownloadQueueEvent.Fail -> onFail(
                state,
                event.taskId,
                event.reason,
                event.nowMs,
                event.jitterUnit,
                config,
                maxSlots,
            )
            is DownloadQueueEvent.SweepDue -> onSweepDue(state, event.nowMs)
            is DownloadQueueEvent.TakeNext -> onTakeNext(state, maxSlots)
        }
    }

    /**
     * 纯退避算术：算第 [attemptsUsed] 次失败后的下一次退避延迟（毫秒）。
     *
     * 口径：`raw = base × multiplier^attempts`（整数迭代乘法，不用浮点幂），封顶夹取到
     * [DownloadBackoffConfig.maxDelayMs]；等量抖动落在 `[ceiling*(1-ratio), ceiling]`，
     * `ratio = 0` 退化为纯指数退避。本函数不记失败历史、不判定该不该重试。
     *
     * @param attemptsUsed 已失败次数；< 0 按 0 处理（内部调用只做 +1 递增）
     * @param config 退避配置（须先过守卫闸）
     * @param jitterUnit 抖动随机单位（约定 [0.0, 1.0)）
     * @return 延迟毫秒（落在 [0, maxDelayMs] 闭区间）
     */
    fun backoffDelayMs(
        attemptsUsed: Int,
        config: DownloadBackoffConfig,
        jitterUnit: Double,
    ): Long {
        val base = config.baseDelayMs
        val ceiling = config.maxDelayMs.coerceAtLeast(base)
        val factor = config.multiplier.coerceAtLeast(1)
        val attempts = attemptsUsed.coerceAtLeast(0)

        var raw = base
        repeat(attempts) {
            if (raw >= ceiling) return@repeat
            val overflow = raw > Long.MAX_VALUE / factor
            raw = if (overflow) ceiling else raw * factor
            if (raw > ceiling) raw = ceiling
        }
        val capped = raw.coerceAtMost(ceiling)

        val ratio = config.jitterRatio.coerceIn(0.0, 1.0)
        val unit = jitterUnit.coerceIn(0.0, 1.0)
        val spread = capped * (1.0 - ratio + ratio * unit)
        return spread.roundToLong().coerceIn(0L, ceiling)
    }

    /** 守卫闸：按固定次序校验槽位 / 队列 / 退避配置；全过返回 `null`，任一不过返回对应拒绝态。 */
    private fun validate(
        maxSlots: Int,
        maxQueued: Int,
        config: DownloadBackoffConfig,
    ): DownloadQueueState.Rejected? {
        val emptyLedger = Ledger(emptyList(), emptyList(), emptyList())
        if (maxSlots <= 0) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.NON_POSITIVE_SLOT_LIMIT,
                reasonText = "槽位上限 $maxSlots 非正，任何任务都出不了队，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        if (maxQueued <= 0) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.NON_POSITIVE_QUEUE_LIMIT,
                reasonText = "队列上限 $maxQueued 非正，名额满即无处可排，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        if (config.maxAttempts < 0) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.NEGATIVE_MAX_ATTEMPTS,
                reasonText = "重试次数 ${config.maxAttempts} 为负，切不出重试节奏，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        if (config.baseDelayMs <= 0L) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.NON_POSITIVE_BASE_DELAY,
                reasonText = "退避基数 ${config.baseDelayMs}ms 非正，排不出正等待间隔，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        if (config.maxDelayMs < config.baseDelayMs) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.CEILING_BELOW_BASE_DELAY,
                reasonText = "退避上限 ${config.maxDelayMs}ms 低于基数 ${config.baseDelayMs}ms，封顶线低于基准，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        if (config.multiplier < 1) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.MULTIPLIER_BELOW_ONE,
                reasonText = "倍率 ${config.multiplier} 小于 1，退避不构成增长节奏，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        if (config.jitterRatio !in 0.0..1.0) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.INVALID_JITTER_RATIO,
                reasonText = "抖动占比 ${config.jitterRatio} 越界，须落在 [0.0, 1.0]，整批未落地",
                inFlight = emptyLedger.inFlight,
                waiting = emptyLedger.waiting,
                parked = emptyLedger.parked,
            )
        }
        return null
    }

    /** 台账快照：各出口态 / 拒绝态均原样带出在途、等待、退避三份列表，规划器不就地改入参。 */
    private data class Ledger(
        val inFlight: List<DownloadRuntimeTask>,
        val waiting: List<DownloadTask>,
        val parked: List<DownloadRetryEntry>,
    )

    private fun ledgerOf(state: DownloadQueueState): Ledger = when (state) {
        is DownloadQueueState.Idle -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.Queued -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.Dispatched -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.ParkedForRetry -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.Exhausted -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.QueueFull -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.NoReadyTask -> Ledger(state.inFlight, state.waiting, state.parked)
        is DownloadQueueState.Rejected -> Ledger(state.inFlight, state.waiting, state.parked)
    }

    /**
     * 入队迁移：空白 / 重复依次挡回；名额未满直接出队，名额满则按 FIFO 入队，队列满回报未入队任务。
     */
    private fun onEnqueue(
        state: DownloadQueueState,
        task: DownloadTask,
        maxSlots: Int,
        maxQueued: Int,
    ): DownloadQueueState {
        val ledger = ledgerOf(state)
        val taskId = task.taskId
        if (taskId.isBlank()) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.BLANK_TASK_ID,
                reasonText = "任务 id 为空白，无标识可去重与回报，本次下载未入队",
                inFlight = ledger.inFlight,
                waiting = ledger.waiting,
                parked = ledger.parked,
            )
        }
        val duplicated = ledger.inFlight.any { it.taskId == taskId } ||
            ledger.waiting.any { it.taskId == taskId } ||
            ledger.parked.any { it.taskId == taskId }
        if (duplicated) {
            return DownloadQueueState.Rejected(
                reason = DownloadRejectReason.DUPLICATE_TASK_ID,
                reasonText = "任务「$taskId」已在途 / 在队 / 在退避台账，重复入队被拒绝",
                inFlight = ledger.inFlight,
                waiting = ledger.waiting,
                parked = ledger.parked,
            )
        }

        if (ledger.inFlight.size < maxSlots) {
            val newInFlight = ledger.inFlight + DownloadRuntimeTask(taskId, 0)
            return DownloadQueueState.Dispatched(
                startedTaskId = taskId,
                queuedCount = ledger.waiting.size,
                inFlightCount = newInFlight.size,
                inFlight = newInFlight,
                waiting = ledger.waiting,
                parked = ledger.parked,
            )
        }
        if (ledger.waiting.size >= maxQueued) {
            return DownloadQueueState.QueueFull(
                queueLimit = maxQueued,
                rejectedTask = task,
                queuedCount = ledger.waiting.size,
                inFlightCount = ledger.inFlight.size,
                inFlight = ledger.inFlight,
                waiting = ledger.waiting,
                parked = ledger.parked,
            )
        }
        val newWaiting = ledger.waiting + task
        return DownloadQueueState.Queued(
            queuedCount = newWaiting.size,
            inFlightCount = ledger.inFlight.size,
            inFlight = ledger.inFlight,
            waiting = newWaiting,
            parked = ledger.parked,
        )
    }

    /** 成功迁移：释放在途名额；等待队列非空时按 FIFO 补位出队；不在途的任务事件原样吸收。 */
    private fun onSucceed(
        state: DownloadQueueState,
        taskId: String,
        maxSlots: Int,
    ): DownloadQueueState {
        val ledger = ledgerOf(state)
        if (ledger.inFlight.none { it.taskId == taskId }) return state
        val remaining = ledger.inFlight.filterNot { it.taskId == taskId }
        return admitNext(remaining, ledger.waiting, ledger.parked, maxSlots)
    }

    /**
     * 失败迁移：次数 +1；达上限进耗尽终态，否则算退避延迟并入退避台账；名额释放后补位队首。
     * 不在途的任务事件原样吸收，台账不变。
     */
    private fun onFail(
        state: DownloadQueueState,
        taskId: String,
        reason: String?,
        nowMs: Long,
        jitterUnit: Double,
        config: DownloadBackoffConfig,
        maxSlots: Int,
    ): DownloadQueueState {
        val ledger = ledgerOf(state)
        val runtime = ledger.inFlight.firstOrNull { it.taskId == taskId } ?: return state
        val remainingInFlight = ledger.inFlight.filterNot { it.taskId == taskId }
        val nextAttempts = runtime.attemptsUsed + 1
        val admitted = ledgerOf(admitNext(remainingInFlight, ledger.waiting, ledger.parked, maxSlots))

        if (nextAttempts >= config.maxAttempts) {
            return DownloadQueueState.Exhausted(
                exhaustedTaskId = taskId,
                attemptsUsed = nextAttempts,
                failureReason = reason,
                inFlightCount = admitted.inFlight.size,
                inFlight = admitted.inFlight,
                waiting = admitted.waiting,
                parked = admitted.parked,
            )
        }

        val delayMs = backoffDelayMs(nextAttempts, config, jitterUnit)
        val nextAttemptAtMs = if (delayMs > Long.MAX_VALUE - nowMs) {
            Long.MAX_VALUE
        } else {
            nowMs + delayMs
        }
        val entry = DownloadRetryEntry(
            taskId = taskId,
            attemptsUsed = nextAttempts,
            nextAttemptAtMs = nextAttemptAtMs,
            delayMs = delayMs,
            failureReason = reason,
        )
        val newParked = (admitted.parked + entry)
            .sortedWith(compareBy({ it.nextAttemptAtMs }, { it.taskId }))
        return DownloadQueueState.ParkedForRetry(
            parkedTaskId = taskId,
            attemptsUsed = nextAttempts,
            nextAttemptAtMs = nextAttemptAtMs,
            delayMs = delayMs,
            inFlightCount = admitted.inFlight.size,
            inFlight = admitted.inFlight,
            waiting = admitted.waiting,
            parked = newParked,
        )
    }

    /** 到点扫描：下次时刻 ≤ nowMs 的退避记录按（时刻, taskId）确定序回收入队；未到点原样保留。 */
    private fun onSweepDue(
        state: DownloadQueueState,
        nowMs: Long,
    ): DownloadQueueState {
        val ledger = ledgerOf(state)
        val due = ledger.parked.filter { it.nextAttemptAtMs <= nowMs }
        if (due.isEmpty()) return state
        val keep = ledger.parked.filterNot { it.nextAttemptAtMs <= nowMs }
        val dueOrdered = due.sortedWith(compareBy({ it.nextAttemptAtMs }, { it.taskId }))
        val recycled = dueOrdered
            .map { DownloadTask(it.taskId, it.attemptsUsed) }
            .filterNot { recycled -> ledger.waiting.any { it.taskId == recycled.taskId } }
        val newWaiting = ledger.waiting + recycled
        return DownloadQueueState.Queued(
            queuedCount = newWaiting.size,
            inFlightCount = ledger.inFlight.size,
            inFlight = ledger.inFlight,
            waiting = newWaiting,
            parked = keep,
        )
    }

    /** 取队：等待队列非空则补位队首；空队列落 [DownloadQueueState.NoReadyTask] 确定序空结果。 */
    private fun onTakeNext(
        state: DownloadQueueState,
        maxSlots: Int,
    ): DownloadQueueState {
        val ledger = ledgerOf(state)
        if (ledger.waiting.isEmpty()) {
            return DownloadQueueState.NoReadyTask(
                inFlightCount = ledger.inFlight.size,
                inFlight = ledger.inFlight,
                waiting = ledger.waiting,
                parked = ledger.parked,
            )
        }
        return admitNext(ledger.inFlight, ledger.waiting, ledger.parked, maxSlots)
    }

    /**
     * 补位规则：等待队列非空且仍有名额 → 队首出队；三份台账随出口态带出。
     * 全空回落空闲态；否则落排队态。
     */
    private fun admitNext(
        inFlight: List<DownloadRuntimeTask>,
        waiting: List<DownloadTask>,
        parked: List<DownloadRetryEntry>,
        maxSlots: Int,
    ): DownloadQueueState {
        if (waiting.isNotEmpty() && inFlight.size < maxSlots) {
            val head = waiting.first()
            val rest = waiting.drop(1)
            val newInFlight = inFlight + DownloadRuntimeTask(head.taskId, head.attemptsUsed)
            return DownloadQueueState.Dispatched(
                startedTaskId = head.taskId,
                queuedCount = rest.size,
                inFlightCount = newInFlight.size,
                inFlight = newInFlight,
                waiting = rest,
                parked = parked,
            )
        }
        if (inFlight.isEmpty() && waiting.isEmpty() && parked.isEmpty()) {
            return DownloadQueueState.Idle(emptyList(), emptyList(), emptyList())
        }
        return DownloadQueueState.Queued(
            queuedCount = waiting.size,
            inFlightCount = inFlight.size,
            inFlight = inFlight,
            waiting = waiting,
            parked = parked,
        )
    }
}
