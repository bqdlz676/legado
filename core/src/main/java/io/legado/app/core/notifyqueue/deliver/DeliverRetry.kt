package io.legado.app.core.notifyqueue.deliver

/**
 * 失败回队计数：投递失败后 attempts+1，未达上限按倍增退避重排，达上限判废弃。纯函数。
 *
 * 〔口径〕
 * 1. 新次数 = attempts + 1；新次数 ≥ maxAttempts → GIVEN_UP，不再回队；
 * 2. 未达上限 → RETRY_QUEUED，退避 = 基数 × 2^(新次数-1)，移位封顶在 [MAX_BACKOFF_SHIFT] 档；
 * 3. 退避基数默认 [DEFAULT_BACKOFF_BASE_MS]，集中常量定义；本件不读时钟、不持随机源。
 */
object DeliverRetry {

    /** 退避基数默认值（毫秒）。兜底口径：首次失败 30 秒后重试，逐次倍增。 */
    const val DEFAULT_BACKOFF_BASE_MS: Long = 30_000L

    /** 退避移位封顶档：2^5 = 32 倍，避免多次失败后退避无限拉长到不可用。 */
    private const val MAX_BACKOFF_SHIFT: Int = 5

    /**
     * 处置一次投递失败。
     *
     * @param task 失败任务；attempts 为失败前次数。
     * @param nowMs 当前时间戳（毫秒，保留入参口径；本件不据此读时钟，供接线层回源）。
     * @param backoffBaseMs 退避基数（毫秒）；必须 > 0，≤0 落废弃兜底不除零。
     * @return 回队 / 废弃回执，见 [RetryOutcome]。
     */
    fun onFailure(
        task: DeliverTask,
        nowMs: Long,
        backoffBaseMs: Long = DEFAULT_BACKOFF_BASE_MS,
    ): RetryOutcome {
        val nextAttempts = task.attempts + 1

        if (nextAttempts >= task.maxAttempts || backoffBaseMs <= 0L) {
            // 达上限或基数非法：废弃出队；基数非法属配参错误，不静默退化成零退避重排。
            return RetryOutcome(
                status = RetryStatus.GIVEN_UP,
                nextTask = null,
                backoffMs = 0L,
                attempts = nextAttempts,
                reasonText = "失败次数 $nextAttempts 达上限 ${task.maxAttempts}（或退避基数非法），任务废弃不再回队",
            )
        }

        val shift = (nextAttempts - 1).coerceAtMost(MAX_BACKOFF_SHIFT)
        val backoffMs = backoffBaseMs shl shift
        val nextTask = task.copy(attempts = nextAttempts)

        return RetryOutcome(
            status = RetryStatus.RETRY_QUEUED,
            nextTask = nextTask,
            backoffMs = backoffMs,
            attempts = nextAttempts,
            reasonText = "当前时刻 $nowMs：失败次数 $nextAttempts / ${task.maxAttempts}，退避 ${backoffMs}ms 后重排队列",
        )
    }
}
