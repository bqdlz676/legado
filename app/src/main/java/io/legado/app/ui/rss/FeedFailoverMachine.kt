package io.legado.app.ui.rss

/**
 * RSS 订阅源失败重试与备用地址切换纯函数机器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 切换口径（自上而下，上层闸不过即终结，不再进入下一分支）：
 * 1. 守卫闸：地址集为空 → 拒绝；重试上限 ≤ 0 → 拒绝；退避间隔档为空 → 拒绝；任一闸不过即终结。
 * 2. 终态吸收：[FeedFailoverState.AllFailed] 与 [FeedFailoverState.Rejected] 为终态，后续事件原样保留。
 * 3. 失败迁移：本地址失败次数 +1；未达重试上限则留在本地址待重试，间隔按退避档递增，档尾重复末档；
 *    达上限后切下一个地址，新地址次数归零；无下一个地址则进全部失败终态。
 * 4. 全局尝试闸：跨地址累计失败次数达 [FeedFailoverLimits.DEFAULT_MAX_FAILURE_ATTEMPTS] 即进终态，
 *    防止地址间无限轮换。
 * 5. 成功迁移：本地址次数立即归零、间隔回零；跨地址累计失败台账保留，不随成功清空。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果逐项一致（幂等）；
 * 地址次序严格按入参列表下标前进，不依赖 hash 序或遍历稳定性。
 */
object FeedFailoverMachine {

    /** 终态细分：地址集耗尽，无下一个备用地址可切。 */
    private const val REASON_EXHAUSTED: String = "ADDRESSES_EXHAUSTED"

    /** 终态细分：跨地址累计失败次数触全局尝试上限。 */
    private const val REASON_ATTEMPT_CAP: String = "ATTEMPT_CAP_REACHED"

    /** 终态细分：状态携带的地址序号在当前地址集内已失效（入参地址集与建机时不一致）。 */
    private const val REASON_INDEX_LOST: String = "ADDRESS_INDEX_LOST"

    /**
     * 建机入口：守卫校验地址集与阈值，通过后落首地址待重试态（次数归零、间隔为零）。
     *
     * @param addresses 候选地址集（入参列表本身不被改写；首项为主源，其余为备用）
     * @param retryLimit 同一地址重试上限（≤ 0 整批拒绝，不静默夹取默认值）
     * @param backoffTiers 退避间隔档（毫秒，按失败次序取档；空集整批拒绝）
     * @param maxFailureAttempts 全局失败尝试总上限（跨地址累计，达到即进终态）
     * @return 待重试 / 拒绝两态之一；拒绝分支带细分码与可展示原因
     */
    fun create(
        addresses: List<FeedAddress>,
        retryLimit: Int = FeedFailoverLimits.DEFAULT_MAX_RETRIES_PER_ADDRESS,
        backoffTiers: List<Long> = FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS,
        maxFailureAttempts: Int = FeedFailoverLimits.DEFAULT_MAX_FAILURE_ATTEMPTS,
    ): FeedFailoverState {
        validate(addresses, retryLimit, backoffTiers)?.let { return it }
        val first = addresses[0]
        return FeedFailoverState.WaitingRetry(
            addressIndex = first.index,
            isPrimary = first.isPrimary,
            reference = first.reference,
            failedAttempts = 0,
            nextIntervalMs = 0L,
            totalFailures = 0,
        )
    }

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态（终态下事件被原样吸收，不再迁移）
     * @param event 启动 / 失败 / 成功事件
     * @param addresses 当前候选地址集（次序即切换次序，不依赖 hash 序）
     * @param retryLimit 同一地址重试上限；默认回源 [FeedFailoverLimits.DEFAULT_MAX_RETRIES_PER_ADDRESS]
     * @param backoffTiers 退避间隔档；默认回源 [FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS]
     * @param maxFailureAttempts 全局失败尝试总上限；默认回源 [FeedFailoverLimits.DEFAULT_MAX_FAILURE_ATTEMPTS]
     * @return 迁移后的状态；终态 / 拒绝分支原样返回当前态
     */
    fun reduce(
        state: FeedFailoverState,
        event: FeedFailoverEvent,
        addresses: List<FeedAddress>,
        retryLimit: Int = FeedFailoverLimits.DEFAULT_MAX_RETRIES_PER_ADDRESS,
        backoffTiers: List<Long> = FeedFailoverLimits.DEFAULT_BACKOFF_INTERVALS_MS,
        maxFailureAttempts: Int = FeedFailoverLimits.DEFAULT_MAX_FAILURE_ATTEMPTS,
    ): FeedFailoverState {
        if (state is FeedFailoverState.AllFailed || state is FeedFailoverState.Rejected) {
            return state
        }
        validate(addresses, retryLimit, backoffTiers)?.let { return it }
        return when (event) {
            is FeedFailoverEvent.Start -> onStart(state, addresses)
            is FeedFailoverEvent.Success -> onSuccess(state, addresses)
            is FeedFailoverEvent.Failure -> onFailure(
                state = state,
                reason = event.reason,
                addresses = addresses,
                retryLimit = retryLimit,
                backoffTiers = backoffTiers,
                maxFailureAttempts = maxFailureAttempts,
            )
        }
    }

    /** 守卫闸：空地址集 → 空集拒绝；重试上限非正 → 上限拒绝；间隔档为空 → 档空拒绝；全过返回 `null`。 */
    private fun validate(
        addresses: List<FeedAddress>,
        retryLimit: Int,
        backoffTiers: List<Long>,
    ): FeedFailoverState.Rejected? {
        if (addresses.isEmpty()) {
            return FeedFailoverState.Rejected(
                reason = FeedFailoverRejectReason.EMPTY_ADDRESSES,
                reasonText = "候选地址集为空，未发起任何刷新与切换",
            )
        }
        if (retryLimit <= 0) {
            return FeedFailoverState.Rejected(
                reason = FeedFailoverRejectReason.NON_POSITIVE_RETRY_LIMIT,
                reasonText = "重试上限 $retryLimit 非正，切不出待重试节奏，整批未落地",
            )
        }
        if (backoffTiers.isEmpty()) {
            return FeedFailoverState.Rejected(
                reason = FeedFailoverRejectReason.EMPTY_BACKOFF_TIERS,
                reasonText = "退避间隔档为空，无下一次重试间隔可取，整批未落地",
            )
        }
        return null
    }

    /** 启动首轮：回到首地址待重试态，本地址次数归零、间隔回零；累计失败台账原样保留。 */
    private fun onStart(state: FeedFailoverState, addresses: List<FeedAddress>): FeedFailoverState {
        val first = addresses[0]
        return FeedFailoverState.WaitingRetry(
            addressIndex = first.index,
            isPrimary = first.isPrimary,
            reference = first.reference,
            failedAttempts = 0,
            nextIntervalMs = 0L,
            totalFailures = totalFailuresOf(state),
        )
    }

    /** 成功：留在当前地址，次数立即归零、间隔回零；累计失败台账保留，失败说明清空。 */
    private fun onSuccess(state: FeedFailoverState, addresses: List<FeedAddress>): FeedFailoverState {
        val index = currentIndexOf(state)
        val current = addresses.getOrNull(index) ?: addresses[0]
        return FeedFailoverState.WaitingRetry(
            addressIndex = current.index,
            isPrimary = current.isPrimary,
            reference = current.reference,
            failedAttempts = 0,
            nextIntervalMs = 0L,
            totalFailures = totalFailuresOf(state),
            failureReason = null,
        )
    }

    /**
     * 失败迁移：累计全局次数 → 触顶终态；本地址次数 +1，未达上限留档待重试，达上限切下一个地址，
     * 无下一个地址进耗尽终态。失败说明原值带入新状态 / 终态，不静默吞掉。
     */
    private fun onFailure(
        state: FeedFailoverState,
        reason: String?,
        addresses: List<FeedAddress>,
        retryLimit: Int,
        backoffTiers: List<Long>,
        maxFailureAttempts: Int,
    ): FeedFailoverState {
        val newTotal = totalFailuresOf(state) + 1
        // 新事件未带说明时沿用前态说明，避免后续空说明把已记录的失败原因静默覆盖。
        val carriedReason = reason ?: priorReasonOf(state)
        val currentIndex = currentIndexOf(state)
        val current = addresses.getOrNull(currentIndex)
            ?: return FeedFailoverState.AllFailed(
                reason = REASON_INDEX_LOST,
                reasonText = "状态携带的地址序号 $currentIndex 不在当前地址集内，进全部失败终态",
                exhaustedAddressCount = addresses.size,
                totalFailures = newTotal,
                failureReason = carriedReason,
            )

        if (newTotal >= maxFailureAttempts) {
            return FeedFailoverState.AllFailed(
                reason = REASON_ATTEMPT_CAP,
                reasonText = "跨地址累计失败 $newTotal 次，达全局尝试上限 $maxFailureAttempts，进全部失败终态",
                exhaustedAddressCount = currentIndex + 1,
                totalFailures = newTotal,
                failureReason = carriedReason,
            )
        }

        val currentAttempts = (state as? FeedFailoverState.WaitingRetry)?.failedAttempts ?: 0
        val nextAttempts = currentAttempts + 1
        if (nextAttempts <= retryLimit) {
            val tierIndex = (nextAttempts - 1).coerceIn(0, backoffTiers.lastIndex)
            return FeedFailoverState.WaitingRetry(
                addressIndex = current.index,
                isPrimary = current.isPrimary,
                reference = current.reference,
                failedAttempts = nextAttempts,
                nextIntervalMs = backoffTiers[tierIndex],
                totalFailures = newTotal,
                failureReason = carriedReason,
            )
        }

        val nextIndex = currentIndex + 1
        val backup = addresses.getOrNull(nextIndex)
            ?: return FeedFailoverState.AllFailed(
                reason = REASON_EXHAUSTED,
                reasonText = "地址集 ${addresses.size} 个候选地址全部失败，无备用地址可切",
                exhaustedAddressCount = addresses.size,
                totalFailures = newTotal,
                failureReason = carriedReason,
            )
        return FeedFailoverState.SwitchedBackup(
            backupIndex = backup.index,
            isPrimary = backup.isPrimary,
            reference = backup.reference,
            totalFailures = newTotal,
            failureReason = carriedReason,
        )
    }

    /** 当前状态所在地址序号：待重试取地址序号，已切备用取备用序号；终态 / 拒绝返回 0（已在调用前吸收）。 */
    private fun currentIndexOf(state: FeedFailoverState): Int = when (state) {
        is FeedFailoverState.WaitingRetry -> state.addressIndex
        is FeedFailoverState.SwitchedBackup -> state.backupIndex
        else -> 0
    }

    /** 跨地址累计失败台账：待重试 / 已切备用取其定格值；终态 / 拒绝返回 0（已在调用前吸收）。 */
    private fun totalFailuresOf(state: FeedFailoverState): Int = when (state) {
        is FeedFailoverState.WaitingRetry -> state.totalFailures
        is FeedFailoverState.SwitchedBackup -> state.totalFailures
        else -> 0
    }

    /** 前态已记录的失败说明：待重试 / 已切备用回带；终态 / 拒绝无前序说明。 */
    private fun priorReasonOf(state: FeedFailoverState): String? = when (state) {
        is FeedFailoverState.WaitingRetry -> state.failureReason
        is FeedFailoverState.SwitchedBackup -> state.failureReason
        else -> null
    }
}
