package io.legado.app.core.a2.net2

import kotlin.math.max
import kotlin.math.min

/** 重试决策分支：再试 / 已耗尽 / 策略非法。 */
enum class RetryOutcome { RETRY, EXHAUSTED, INVALID }

/**
 * 一次重试决策结果。
 * @param outcome 分支标记；[RetryOutcome.EXHAUSTED] 与 [RetryOutcome.INVALID] 下 delayMillis 恒 0。
 * @param delayMillis 下次重试前等待毫秒；RETRY 分支已含上限与抖动。
 */
data class RetryDecision(val outcome: RetryOutcome, val delayMillis: Long)

/**
 * 指数退避 + 上限 + 抖动策略。
 * maxAttempts ≤0 判 invalid：不产生任何重试，避免把「没配次数」当成「无限重试」死循环。
 *
 * @param maxAttempts 最多重试次数（不含首次请求）；≤0 策略非法
 * @param baseDelayMillis 首次退避毫秒；≤0 策略非法
 * @param maxDelayMillis 单次退避毫秒上限；≤0 策略非法
 * @param jitterFraction 抖动幅度 0..1，按 ±比例上下浮动；0 为关闭抖动
 */
class RetryPolicy(
    val maxAttempts: Int,
    val baseDelayMillis: Long,
    val maxDelayMillis: Long,
    val jitterFraction: Double,
) {

    /** 策略是否非法：任一闸位非正数即不生成决策，交上层走直连失败支路。 */
    val invalid: Boolean = maxAttempts <= 0 || baseDelayMillis <= 0 || maxDelayMillis <= 0

    /**
     * 按已尝试次数决策。attempt 从 1 起；超过 maxAttempts 标 EXHAUSTED 并返 0 延迟，
     * 调用方据此停止重试，本层不自带循环。
     */
    fun decide(attempt: Int): RetryDecision {
        if (invalid || attempt < 1) return RetryDecision(RetryOutcome.INVALID, 0L)
        if (attempt > maxAttempts) return RetryDecision(RetryOutcome.EXHAUSTED, 0L)
        return RetryDecision(RetryOutcome.RETRY, backoffDelay(attempt))
    }

    /** 指数退避：基数逐次翻倍，先被上限截断再叠加抖动，保证不超 maxDelayMillis。 */
    private fun backoffDelay(attempt: Int): Long {
        var factor = 1L
        repeat(attempt - 1) { factor = min(factor * 2, maxDelayMillis) }
        val capped = min(baseDelayMillis * factor, maxDelayMillis)
        return addJitter(attempt, capped)
    }

    /**
     * 确定性伪抖动：不引 Random，按 attempt 派生 ±fraction 分量。
     * 为什么可回放：测试对账与日志复盘需要同输入同延迟；随机源会让期望值无法固定。
     */
    private fun addJitter(attempt: Int, delay: Long): Long {
        if (jitterFraction <= 0.0) return delay
        val seed = (attempt.toLong() * 2654435761L) and 0xFFFF
        val unit = seed.toDouble() / 65535.0
        val delta = delay * jitterFraction * (unit * 2.0 - 1.0)
        return max(0L, (delay + delta).toLong())
    }
}
