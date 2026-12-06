package io.legado.app.core.syncdeepen.retry

/**
 * 重试会话状态：已尝试次数 + 连续连败计数 + 上次退避 + 是否处于长冷却。
 * 不可变；每次推进返回新状态，便于回放与单测核对口径。
 *
 * @param attempt 累计已尝试次数（成功清零后从 0 重计）。
 * @param consecutiveFailures 连续失败次数；一旦成功即清零。
 * @param lastBackoffMs 上次决策给出的退避时长（毫秒）；未退避为 0。
 * @param cooledDown 本次是否处于长冷却路径。
 */
data class RetryState(
    val attempt: Int,
    val consecutiveFailures: Int,
    val lastBackoffMs: Long,
    val cooledDown: Boolean,
) {
    companion object {
        /** 全新会话：零尝试、零连败、零退避、未冷却。 */
        fun fresh(): RetryState = RetryState(
            attempt = 0,
            consecutiveFailures = 0,
            lastBackoffMs = 0,
            cooledDown = false,
        )
    }
}
