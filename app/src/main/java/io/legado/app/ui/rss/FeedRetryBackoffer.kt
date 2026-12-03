package io.legado.app.ui.rss

/**
 * RSS 订阅刷新单源重试退避纯函数机器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 迁移口径（自上而下，上层闸不过即终结，不再进入下一分支）：
 * 1. 守卫闸：首次延迟非正 → 拒绝；倍率小于 1 → 拒绝；最大延迟小于首次延迟 → 拒绝；
 *    最大次数非正 → 拒绝；抖动上限为负 → 拒绝；任一闸不过即落 [FeedRetryState.Rejected]。
 * 2. 终态吸收：[FeedRetryState.Terminated] 与 [FeedRetryState.Rejected] 为终态；终态后再来可重试失败
 *    （排程请求）显式拒绝 [FeedRetryRejectReason.SCHEDULE_AFTER_TERMINATED]，成功 / 不可重试事件原样吸收。
 * 3. 成功迁移：[FeedRetryEvent.Success] 立即进成功终态，不再排程。
 * 4. 不可重试迁移：[FeedRetryEvent.NonRetryableFailure] 立即进不可重试终态，不退避、不排程。
 * 5. 可重试失败迁移：已试次数 +1；达到上限进达上限终态；否则基准延迟按倍率指数增长、在封顶值处
 *    封顶（封顶后仍继续尝试直到次数上限），再叠加确定性 ±抖动偏移，落已排程态。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参；同一输入两次调用结果逐项一致（幂等）；
 * 抖动为确定性整数算术（同输入同输出），不引入随机源；延迟次序只由尝试次数与配置决定，不依赖
 * hash 序或遍历稳定性。
 */
object FeedRetryBackoffer {

    /** 成功终态短句：成功即收口，不再排程重试。 */
    private const val TEXT_SUCCESS: String = "刷新成功，退避循环收口，不再排程重试"

    /** 达上限终态短句：次数耗尽，退避不再继续。 */
    private const val TEXT_CAP_REACHED: String = "已达最大尝试次数，退避耗尽，不再排程重试"

    /** 不可重试终态短句：错误归类不退避。 */
    private const val TEXT_NON_RETRYABLE: String = "错误归类为不可重试，退避不适用，立即收口"

    /**
     * 建机入口：守卫校验配置，通过后落初始已排程态（已试次数 0，下次延迟取首次延迟基准）。
     *
     * @param config 退避配置（五项阈值；非法阈值落拒绝态，不静默夹取默认值）
     * @return 已排程 / 拒绝两态之一；拒绝分支带细分码与可展示原因
     */
    fun create(config: FeedRetryBackoffConfig): FeedRetryState {
        validate(config)?.let { return it }
        return FeedRetryState.Scheduled(
            nextDelayMs = config.firstDelayMs,
            attemptsUsed = 0,
        )
    }

    /**
     * 迁移入口（纯函数 `next`）：返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态（终态下排程事件显式拒绝，其余事件原样吸收）
     * @param event 成功 / 可重试失败 / 不可重试失败事件
     * @param config 退避配置；默认回源 [FeedRetryBackoffConfig.defaults]
     * @return 迁移后的状态；拒绝分支带细分码与原因
     */
    fun next(
        state: FeedRetryState,
        event: FeedRetryEvent,
        config: FeedRetryBackoffConfig = FeedRetryBackoffConfig.defaults(),
    ): FeedRetryState {
        if (state is FeedRetryState.Rejected) return state
        if (state is FeedRetryState.Terminated) return onTerminalEvent(state, event)

        validate(config)?.let { return it }
        val scheduled = state as FeedRetryState.Scheduled
        return when (event) {
            is FeedRetryEvent.Success -> onSuccess(scheduled)
            is FeedRetryEvent.NonRetryableFailure ->
                onNonRetryable(scheduled, event.reason)
            is FeedRetryEvent.Failure -> onFailure(scheduled, event.reason, config)
        }
    }

    /** 守卫闸：按固定次序校验五项配置；全过返回 `null`，任一不过返回对应拒绝态。 */
    private fun validate(config: FeedRetryBackoffConfig): FeedRetryState.Rejected? {
        if (config.firstDelayMs <= 0L) {
            return FeedRetryState.Rejected(
                reason = FeedRetryRejectReason.FIRST_DELAY_NON_POSITIVE,
                reasonText = "首次延迟 ${config.firstDelayMs}ms 非正，排不出正等待间隔，整批未落地",
            )
        }
        if (config.multiplier < 1) {
            return FeedRetryState.Rejected(
                reason = FeedRetryRejectReason.MULTIPLIER_BELOW_ONE,
                reasonText = "倍率 ${config.multiplier} 小于 1，退避不构成增长节奏，整批未落地",
            )
        }
        if (config.maxDelayMs < config.firstDelayMs) {
            return FeedRetryState.Rejected(
                reason = FeedRetryRejectReason.MAX_DELAY_BELOW_FIRST,
                reasonText = "最大延迟 ${config.maxDelayMs}ms 小于首次延迟 ${config.firstDelayMs}ms，封顶线低于基准，整批未落地",
            )
        }
        if (config.maxAttempts <= 0) {
            return FeedRetryState.Rejected(
                reason = FeedRetryRejectReason.MAX_ATTEMPTS_NON_POSITIVE,
                reasonText = "最大尝试次数 ${config.maxAttempts} 非正，切不出重试节奏，整批未落地",
            )
        }
        if (config.jitterCapMs < 0L) {
            return FeedRetryState.Rejected(
                reason = FeedRetryRejectReason.JITTER_CAP_NEGATIVE,
                reasonText = "抖动上限 ${config.jitterCapMs}ms 为负，上下界取不到闭区间，整批未落地",
            )
        }
        return null
    }

    /** 终态事件分流：可重试失败（排程请求）显式拒绝；成功 / 不可重试事件原样吸收终态。 */
    private fun onTerminalEvent(
        state: FeedRetryState.Terminated,
        event: FeedRetryEvent,
    ): FeedRetryState = when (event) {
        is FeedRetryEvent.Failure -> FeedRetryState.Rejected(
            reason = FeedRetryRejectReason.SCHEDULE_AFTER_TERMINATED,
            reasonText = "状态已终止（${state.reason}），不再受理排程请求，退避循环不复活",
        )
        is FeedRetryEvent.Success, is FeedRetryEvent.NonRetryableFailure -> state
    }

    /** 成功：落成功终态，已试次数定格当前值。 */
    private fun onSuccess(state: FeedRetryState.Scheduled): FeedRetryState.Terminated =
        FeedRetryState.Terminated(
            reason = FeedRetryTerminateReason.SUCCESS,
            reasonText = TEXT_SUCCESS,
            attemptsUsed = state.attemptsUsed,
        )

    /** 不可重试失败：落不可重试终态，失败说明原值带入。 */
    private fun onNonRetryable(
        state: FeedRetryState.Scheduled,
        reason: String?,
    ): FeedRetryState.Terminated = FeedRetryState.Terminated(
        reason = FeedRetryTerminateReason.NON_RETRYABLE_ERROR,
        reasonText = TEXT_NON_RETRYABLE,
        attemptsUsed = state.attemptsUsed,
        failureReason = reason,
    )

    /**
     * 可重试失败：次数 +1，达上限进终态；否则基准延迟指数增长并封顶，叠加确定性抖动后排程。
     */
    private fun onFailure(
        state: FeedRetryState.Scheduled,
        reason: String?,
        config: FeedRetryBackoffConfig,
    ): FeedRetryState {
        val nextAttempts = state.attemptsUsed + 1
        if (nextAttempts >= config.maxAttempts) {
            return FeedRetryState.Terminated(
                reason = FeedRetryTerminateReason.CAP_REACHED,
                reasonText = TEXT_CAP_REACHED,
                attemptsUsed = nextAttempts,
                failureReason = reason,
            )
        }
        val base = cappedBaseDelay(config, nextAttempts)
        val delay = applyJitter(base, nextAttempts, config)
        return FeedRetryState.Scheduled(
            nextDelayMs = delay,
            attemptsUsed = nextAttempts,
        )
    }

    /**
     * 基准延迟：firstDelayMs × multiplier^attempts（整数迭代乘法，不用浮点幂），封顶 maxDelayMs；
     * 封顶后不再放大，但调用方仍会继续计数直到次数上限。
     */
    private fun cappedBaseDelay(config: FeedRetryBackoffConfig, attempts: Int): Long {
        var base = config.firstDelayMs
        repeat(attempts) {
            if (base >= config.maxDelayMs) return config.maxDelayMs
            base = base * config.multiplier
        }
        return base.coerceAtMost(config.maxDelayMs)
    }

    /**
     * 确定性抖动：偏移 = 伪散列整数按 (2·cap+1) 取模后平移到 [-cap, cap]；同尝试次数同配置同输出，
     * 不读随机源。最终延迟夹回 [0, maxDelayMs] 闭区间。
     */
    private fun applyJitter(base: Long, attempts: Int, config: FeedRetryBackoffConfig): Long {
        if (config.jitterCapMs == 0L) return base.coerceIn(0L, config.maxDelayMs)
        val spread = 2 * config.jitterCapMs + 1
        val knuth = attempts * 2_654_435_761L
        val raw = (knuth and 0x7FFFFFFFL) % spread
        val offset = raw - config.jitterCapMs
        return (base + offset).coerceIn(0L, config.maxDelayMs)
    }
}
