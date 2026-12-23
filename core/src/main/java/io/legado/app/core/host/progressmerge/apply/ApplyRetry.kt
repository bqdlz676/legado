package io.legado.app.core.host.progressmerge.apply

/**
 * 失败重试策略：次数上限 + 指数退避；nowMs 由入参推进，本类不读系统钟。
 *
 * 退避序列：第 1 次失败后等待 [backoffStepMs]，之后逐次翻倍 ——
 * `step, 2·step, 4·step, …`；attempt 从 1 起计（已失败次数）。
 *
 * @param maxAttempts 最多尝试次数（含首次）。
 * @param backoffStepMs 退避步长（毫秒），不可为负。
 */
class ApplyRetry(
    val maxAttempts: Int,
    val backoffStepMs: Long,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts 至少为 1" }
        require(backoffStepMs >= 0L) { "backoffStepMs 不可为负" }
    }

    /** 已失败 attempt 次后是否还应重试：attempt < maxAttempts。 */
    fun shouldRetry(attempt: Int): Boolean = attempt in 1 until maxAttempts

    /** 第 attempt 次失败后的退避毫秒数：step · 2^(attempt-1)；位移上限 62 防 Long 溢出。 */
    fun delayMs(attempt: Int): Long {
        val shift = (attempt - 1).coerceAtLeast(0).coerceAtMost(62)
        return backoffStepMs shl shift
    }

    /** 下一次重试时刻 = nowMs + 退避时长；nowMs 由调用方传入。 */
    fun retryAtMs(attempt: Int, nowMs: Long): Long = nowMs + delayMs(attempt)

    companion object {
        /** 常见档：3 次尝试，步长 1 秒。 */
        val DEFAULT: ApplyRetry = ApplyRetry(maxAttempts = 3, backoffStepMs = 1_000L)
    }
}
