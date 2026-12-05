package io.legado.app.ui.download

/**
 * 下载重试退避纯函数规划器（状态机迁移内核，零线程、零全局状态、零平台依赖）。
 *
 * 为什么归本件：登记入途、成功清零、可重试失败计数与指数退避排队、不可重试错误立即
 * 放弃、次数耗尽收口，都是纯规则，可在纯 JVM 下单测；真正的协程调度 / 线程池 / 网络 IO /
 * 磁盘写归接线层，本件只产出「下一条台账怎么迁」的状态快照。
 *
 * 〔纯度承诺〕不读系统时钟、不引 `Random`、不起协程、不抛运行时异常、不就地改动入参；
 * 同一输入两次迁移结果逐项一致（幂等）。退避次序只由尝试次数与配置决定，不依赖 hash 序。
 *
 * 〔迁移口径〕自上而下，上层闸不过即终结：
 * 1. 拒绝态为终态，后续事件原样吸收。
 * 2. 守卫闸：次数为负 / 基数非正 / 封顶低于基数 / 倍率小于 1，任一不过落 [DownloadRetryState.Rejected]。
 * 3. 登记：空白 / 重复依次挡回；通过后入在途，已试次数 0。
 * 4. 成功：在途记录连同重试计数一并移除；不在途落 [DownloadRetryState.AbsentNoOp]。
 * 5. 不可重试失败：立即移出在途放弃，不退避、不入台账。
 * 6. 可重试失败：次数 +1；达上限进耗尽终态；否则整数迭代乘法指数增长、封顶夹取后入退避台账。
 */
object DownloadRetryPlanner {

    /**
     * 建机入口：守卫闸先校验退避配置；全过返回空台账初始态，任一非法落拒绝态。
     *
     * @param config 退避配置（基数 / 封顶 / 倍率 / 次数）
     * @return 空闲初始态 / 拒绝态之一
     */
    fun create(config: DownloadRetryConfig = DownloadRetryConfig.defaults()): DownloadRetryState {
        validate(config)?.let { return it }
        return DownloadRetryState.Idle(
            inFlight = emptyList(),
            parked = emptyList(),
        )
    }

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态（拒绝态为终态，后续事件原样吸收）
     * @param event 登记 / 重新进入 / 成功 / 可重试失败 / 不可重试失败事件
     * @param config 退避配置；默认回源 [DownloadRetryConfig.defaults]
     * @return 迁移后的状态；拒绝分支带细分码与可展示原因
     */
    fun advance(
        state: DownloadRetryState,
        event: DownloadRetryEvent,
        config: DownloadRetryConfig = DownloadRetryConfig.defaults(),
    ): DownloadRetryState {
        if (state is DownloadRetryState.Rejected) return state
        val ledger = ledgerOf(state)
        validate(config)?.let {
            return DownloadRetryState.Rejected(
                reason = it.reason,
                reasonText = it.reasonText,
                inFlight = ledger.inFlight,
                parked = ledger.parked,
            )
        }
        return when (event) {
            is DownloadRetryEvent.Register -> onRegister(ledger, event.taskId)
            is DownloadRetryEvent.Reenter -> onReenter(ledger, event.taskId)
            is DownloadRetryEvent.Success -> onSuccess(ledger, event.taskId)
            is DownloadRetryEvent.RetryableFailure ->
                onRetryableFailure(ledger, event.taskId, event.reason, config)
            is DownloadRetryEvent.NonRetryableFailure ->
                onNonRetryableFailure(ledger, event.taskId, event.reason)
        }
    }

    /**
     * 纯退避算术：算第 [attemptsUsed] 次失败后的下一次退避延迟（毫秒）。
     *
     * 口径：`raw = base × multiplier^attempts`（整数迭代乘法，不用浮点幂），封顶夹取到
     * [DownloadRetryConfig.maxDelayMs]；乘法前先做溢出判守，溢出即落封顶值，不产生包装回绕。
     * 本函数不记失败历史、不判定该不该重试。
     *
     * @param attemptsUsed 已失败次数；< 0 按 0 处理（内部调用只做 +1 递增）
     * @param config 退避配置（须先过守卫闸）
     * @return 延迟毫秒（落在 [0, maxDelayMs] 闭区间）
     */
    fun backoffDelayMs(attemptsUsed: Int, config: DownloadRetryConfig): Long {
        val ceiling = config.maxDelayMs.coerceAtLeast(config.baseDelayMs)
        val factor = config.multiplier.coerceAtLeast(1)
        // 第 1 次失败取基数，其后每次失败乘倍率：指数 = 已失败次数 - 1。
        val exponent = (attemptsUsed.coerceAtLeast(0) - 1).coerceAtLeast(0)
        var raw = config.baseDelayMs
        repeat(exponent) {
            if (raw >= ceiling) return@repeat
            raw = if (raw > Long.MAX_VALUE / factor) ceiling else raw * factor
            if (raw > ceiling) raw = ceiling
        }
        return raw.coerceIn(0L, ceiling)
    }

    /** 守卫闸：按固定次序校验四项配置；全过返回 `null`，任一不过返回对应拒绝态。 */
    private fun validate(config: DownloadRetryConfig): DownloadRetryState.Rejected? {
        if (config.maxAttempts < 0) {
            return DownloadRetryState.Rejected(
                reason = DownloadRetryRejectReason.NEGATIVE_MAX_ATTEMPTS,
                reasonText = "重试次数 ${config.maxAttempts} 为负，切不出重试节奏，整批未落地",
                inFlight = emptyList(),
                parked = emptyList(),
            )
        }
        if (config.baseDelayMs <= 0L) {
            return DownloadRetryState.Rejected(
                reason = DownloadRetryRejectReason.NON_POSITIVE_BASE_DELAY,
                reasonText = "退避基数 ${config.baseDelayMs}ms 非正，排不出正等待间隔，整批未落地",
                inFlight = emptyList(),
                parked = emptyList(),
            )
        }
        if (config.maxDelayMs < config.baseDelayMs) {
            return DownloadRetryState.Rejected(
                reason = DownloadRetryRejectReason.CEILING_BELOW_BASE_DELAY,
                reasonText = "退避上限 ${config.maxDelayMs}ms 低于基数 ${config.baseDelayMs}ms，封顶线低于基准，整批未落地",
                inFlight = emptyList(),
                parked = emptyList(),
            )
        }
        if (config.multiplier < 1) {
            return DownloadRetryState.Rejected(
                reason = DownloadRetryRejectReason.MULTIPLIER_BELOW_ONE,
                reasonText = "倍率 ${config.multiplier} 小于 1，退避不构成增长节奏，整批未落地",
                inFlight = emptyList(),
                parked = emptyList(),
            )
        }
        return null
    }

    /** 台账快照：各出口态 / 拒绝态均原样带出在途、退避两份列表，规划器不就地改入参。 */
    private data class Ledger(
        val inFlight: List<DownloadRetryRuntime>,
        val parked: List<DownloadRetryRecord>,
    )

    private fun ledgerOf(state: DownloadRetryState): Ledger = when (state) {
        is DownloadRetryState.Idle -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.Active -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.RetryScheduled -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.Exhausted -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.DroppedNonRetryable -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.ClearedSuccess -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.AbsentNoOp -> Ledger(state.inFlight, state.parked)
        is DownloadRetryState.Rejected -> Ledger(state.inFlight, state.parked)
    }

    /** 登记迁移：空白 / 重复依次挡回；通过后入在途，已试次数 0。 */
    private fun onRegister(ledger: Ledger, taskId: String): DownloadRetryState {
        if (taskId.isBlank()) {
            return DownloadRetryState.Rejected(
                reason = DownloadRetryRejectReason.BLANK_TASK_ID,
                reasonText = "任务 id 为空白，无标识可去重与回报，本次登记未入途",
                inFlight = ledger.inFlight,
                parked = ledger.parked,
            )
        }
        val duplicated = ledger.inFlight.any { it.taskId == taskId } ||
            ledger.parked.any { it.taskId == taskId }
        if (duplicated) {
            return DownloadRetryState.Rejected(
                reason = DownloadRetryRejectReason.DUPLICATE_TASK_ID,
                reasonText = "任务「$taskId」已在途 / 在退避台账，重复登记被拒绝",
                inFlight = ledger.inFlight,
                parked = ledger.parked,
            )
        }
        val newInFlight = ledger.inFlight + DownloadRetryRuntime(taskId, 0)
        return DownloadRetryState.Active(newInFlight, ledger.parked)
    }

    /** 重新进入迁移：台账中同标识记录取回在途，已试次数原样保留；无记录则未命中吸收。 */
    private fun onReenter(ledger: Ledger, taskId: String): DownloadRetryState {
        val record = ledger.parked.firstOrNull { it.taskId == taskId }
            ?: return DownloadRetryState.AbsentNoOp(taskId, ledger.inFlight, ledger.parked)
        val keptParked = ledger.parked.filterNot { it.taskId == taskId }
        val runtime = DownloadRetryRuntime(record.taskId, record.attemptsUsed)
        return DownloadRetryState.Active(ledger.inFlight + runtime, keptParked)
    }

    /** 成功迁移：移除在途记录并清零其重试计数，台账同标识条目同步清除；不在途则未命中吸收。 */
    private fun onSuccess(ledger: Ledger, taskId: String): DownloadRetryState {
        val runtime = ledger.inFlight.firstOrNull { it.taskId == taskId }
            ?: return DownloadRetryState.AbsentNoOp(taskId, ledger.inFlight, ledger.parked)
        val remainingInFlight = ledger.inFlight.filterNot { it.taskId == taskId }
        val remainingParked = ledger.parked.filterNot { it.taskId == taskId }
        return DownloadRetryState.ClearedSuccess(
            taskId = taskId,
            attemptsUsed = runtime.attemptsUsed,
            inFlight = remainingInFlight,
            parked = remainingParked,
        )
    }

    /**
     * 可重试失败迁移：次数 +1；达上限进耗尽终态，否则算退避延迟并入退避台账。
     * 不在途的任务事件原样吸收，台账不变。
     */
    private fun onRetryableFailure(
        ledger: Ledger,
        taskId: String,
        reason: String,
        config: DownloadRetryConfig,
    ): DownloadRetryState {
        val runtime = ledger.inFlight.firstOrNull { it.taskId == taskId }
            ?: return DownloadRetryState.AbsentNoOp(taskId, ledger.inFlight, ledger.parked)
        val remainingInFlight = ledger.inFlight.filterNot { it.taskId == taskId }
        val nextAttempts = runtime.attemptsUsed + 1

        if (nextAttempts >= config.maxAttempts) {
            return DownloadRetryState.Exhausted(
                exhaustedTaskId = taskId,
                attemptsUsed = nextAttempts,
                lastReason = reason,
                inFlight = remainingInFlight,
                parked = ledger.parked,
            )
        }

        val delayMs = backoffDelayMs(nextAttempts, config)
        val record = DownloadRetryRecord(
            taskId = taskId,
            attemptsUsed = nextAttempts,
            nextDelayMs = delayMs,
            lastReason = reason,
        )
        val newParked = (ledger.parked + record)
            .sortedWith(compareBy({ it.nextDelayMs }, { it.taskId }))
        return DownloadRetryState.RetryScheduled(
            parkedTaskId = taskId,
            attemptsUsed = nextAttempts,
            nextDelayMs = delayMs,
            inFlight = remainingInFlight,
            parked = newParked,
        )
    }

    /** 不可重试失败迁移：立即移出在途放弃，不退避、不入台账；不在途则未命中吸收。 */
    private fun onNonRetryableFailure(
        ledger: Ledger,
        taskId: String,
        reason: String,
    ): DownloadRetryState {
        val runtime = ledger.inFlight.firstOrNull { it.taskId == taskId }
            ?: return DownloadRetryState.AbsentNoOp(taskId, ledger.inFlight, ledger.parked)
        val remainingInFlight = ledger.inFlight.filterNot { it.taskId == taskId }
        return DownloadRetryState.DroppedNonRetryable(
            taskId = taskId,
            lastReason = reason,
            inFlight = remainingInFlight,
            parked = ledger.parked,
        )
    }
}
