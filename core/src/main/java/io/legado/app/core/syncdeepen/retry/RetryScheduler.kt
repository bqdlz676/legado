package io.legado.app.core.syncdeepen.retry

/**
 * 失败重试退避调度：指数退避封顶、最大次数截断、连败触发长冷却、成功即清零。
 * 纯 JVM 纯函数：时间一律入参，不读系统时钟、不接调度器、不做随机抖动。
 */
object RetryScheduler {

    /**
     * 决策下一次是否继续重试及退避时长。
     *
     * 裁决优先级（高到低）：
     * 1. 已达最大次数 → 耗尽，不再退避；
     * 2. 连败达阈值 → 长冷却，跳过本次指数退避，给对端恢复时间；
     * 3. 否则按 attempt 次指数增长，超过上限即封顶。
     *
     * @param state 当前重试会话状态。
     * @param policy 退避策略参数。
     * @param nowMs 裁决时刻（毫秒），由调用方入参。
     */
    fun nextDecision(state: RetryState, policy: RetryPolicy, nowMs: Long): RetryDecision {
        if (state.attempt >= policy.maxAttempts) {
            val trace = RetryTrace(
                RetryReason.Exhausted,
                attempt = state.attempt,
                backoffMs = 0,
                decidedAtMs = nowMs,
                note = "已达最大次数 ${policy.maxAttempts}，不再退避",
            )
            return RetryDecision(proceed = false, backoffMs = 0, reason = RetryReason.Exhausted, state = state, traces = listOf(trace))
        }

        if (state.consecutiveFailures >= policy.consecutiveFailThreshold) {
            // 长冷却优先于指数：连败说明对端持续不可用，指数小退避只会反复打上去。
            val trace = RetryTrace(
                RetryReason.LongCooldown,
                attempt = state.attempt,
                backoffMs = policy.longCooldownMs,
                decidedAtMs = nowMs,
                note = "连续 ${state.consecutiveFailures} 次失败，进入长冷却 ${policy.longCooldownMs}ms",
            )
            return RetryDecision(proceed = true, backoffMs = policy.longCooldownMs, reason = RetryReason.LongCooldown, state = state, traces = listOf(trace))
        }

        val raw = exponential(policy.baseDelayMs, policy.backoffFactor, state.attempt, policy.maxDelayMs)
        val capped = raw > policy.maxDelayMs
        val backoff = minOf(raw, policy.maxDelayMs)
        val reason = if (capped) RetryReason.Capped else RetryReason.Exponential
        val trace = RetryTrace(
            reason,
            attempt = state.attempt,
            backoffMs = backoff,
            decidedAtMs = nowMs,
            note = if (capped) "指数值超过上限，封顶到 ${backoff}ms" else "指数退避 ${backoff}ms",
        )
        return RetryDecision(proceed = true, backoffMs = backoff, reason = reason, state = state, traces = listOf(trace))
    }

    /** 记录一次失败：累计尝试 +1、连败 +1；冷却标记由下次决策裁决。 */
    fun recordFailure(state: RetryState): RetryState = state.copy(
        attempt = state.attempt + 1,
        consecutiveFailures = state.consecutiveFailures + 1,
    )

    /**
     * 记录一次成功：失败计数全部清零。
     * 为什么整份状态复位而非只清连败：成功代表会话已恢复，上次退避与冷却标记都不再有效，
     * 保留旧值会让下一段会话误判还在冷却中。
     */
    fun recordSuccess(): RetryState = RetryState.fresh()

    /** 指数增长：base × factor^attempt；循环内一旦超过封顶即停止放大，避免 Double 溢出。 */
    private fun exponential(base: Long, factor: Double, attempt: Int, maxDelayMs: Long): Long {
        if (attempt <= 0) return base
        var delay = base.toDouble()
        repeat(attempt) {
            delay *= factor
            if (delay > maxDelayMs) return maxDelayMs.toDouble().toLong()
        }
        return delay.toLong()
    }
}

/**
 * 重试决策结果。
 * @param proceed 是否还应继续重试；false 表示已耗尽。
 * @param backoffMs 建议退避时长（毫秒）；耗尽为 0。
 * @param reason 裁决原因，见 [RetryReason]。
 * @param state 决策时对应的会话状态。
 * @param traces 本次决策留痕。
 */
data class RetryDecision(
    val proceed: Boolean,
    val backoffMs: Long,
    val reason: RetryReason,
    val state: RetryState,
    val traces: List<RetryTrace>,
)
