package io.legado.app.core.syncdeepen.retry

/**
 * 重试退避策略参数；构造即校验，非法参数直接拒绝，不在运行期静默放宽。
 * 纯 JVM：参数全部为基础类型，不读系统时钟。
 *
 * @param maxAttempts 最大尝试次数（含首次）；达到后不再退避，直接判耗尽。
 * @param baseDelayMs 首次重试基准退避（毫秒）。
 * @param maxDelayMs 单次退避封顶（毫秒）；不得小于基准退避。
 * @param backoffFactor 指数底数；不得小于 1.0，小于 1 会让退避逐次缩短，失去退避意义。
 * @param longCooldownMs 连续失败达阈值后的长冷却时长（毫秒）。
 * @param consecutiveFailThreshold 触发长冷却的连续失败次数阈值；至少 1。
 */
data class RetryPolicy(
    val maxAttempts: Int,
    val baseDelayMs: Long,
    val maxDelayMs: Long,
    val backoffFactor: Double,
    val longCooldownMs: Long,
    val consecutiveFailThreshold: Int,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts 至少为 1" }
        require(baseDelayMs >= 0) { "baseDelayMs 不得为负" }
        require(maxDelayMs >= baseDelayMs) { "maxDelayMs 不得小于 baseDelayMs" }
        require(backoffFactor >= 1.0) { "backoffFactor 不得小于 1.0" }
        require(longCooldownMs >= 0) { "longCooldownMs 不得为负" }
        require(consecutiveFailThreshold >= 1) { "consecutiveFailThreshold 至少为 1" }
    }

    companion object {
        /** 出厂默认：5 次尝试、1 秒起步、30 秒封顶、2 倍指数、5 分钟长冷却、3 连败触发。 */
        fun default(): RetryPolicy = RetryPolicy(
            maxAttempts = 5,
            baseDelayMs = 1_000,
            maxDelayMs = 30_000,
            backoffFactor = 2.0,
            longCooldownMs = 300_000,
            consecutiveFailThreshold = 3,
        )
    }
}
