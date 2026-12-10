package io.legado.app.core.a2.host2

/**
 * 限流决策分支（纯 JVM 内核，零平台依赖）。
 * 桶空标 throttled 直接返回，不挂起、不排队：限流是保护上游的闸，阻塞等待会把
 * 瞬时压力攒成调用方积压；是否重试交上层策略，本层只给可否放行。
 */
enum class RateOutcome { GRANTED, THROTTLED, INVALID_POLICY }

/**
 * 一次限流决策的不可变结果。
 * @param outcome 决策分支。
 * @param remaining 决策后桶内剩余令牌（可为小数）；[RateOutcome.INVALID_POLICY] 时恒 0。
 */
data class RateDecision(val outcome: RateOutcome, val remaining: Double)

private class Bucket(var tokens: Double, var lastMillis: Long)

/**
 * 按域名的令牌桶限流器：每个域名独立一桶，容量 [capacity]，每秒回补 [refillPerSec] 个令牌。
 *
 * 取值理由：容量 5 对应阅读器翻页 + 少量并发预取的一小阵突发，不让正常连刷被第一桶卡住；
 * 回补 1/秒对应单域名低频回源，压住失控重试打向同一站点的雪崩。令牌按流逝时间连续回补，
 * 不依赖固定间隔心跳；nowMillis 由调用方注入，测试可回放，本层不挂系统时钟。
 *
 * 本层不做并发锁：纯内核保持单线程可回放，多线程装配由上层加锁包一层。
 */
class TokenBucketRateLimiter(
    val capacity: Int,
    val refillPerSec: Int,
) {

    /** 策略非法：容量或速率 ≤0，不建桶也不放行，交上层改配置。 */
    val invalid: Boolean = capacity <= 0 || refillPerSec <= 0

    private val buckets = HashMap<String, Bucket>()

    /**
     * 申请一个令牌。
     * @param host 域名；空白主机判 THROTTLED，不为空键建桶。
     * @param nowMillis 单调时钟毫秒，只做差值比较。
     */
    fun acquire(host: String, nowMillis: Long): RateDecision {
        if (invalid) return RateDecision(RateOutcome.INVALID_POLICY, 0.0)
        if (host.isBlank()) return RateDecision(RateOutcome.THROTTLED, 0.0)

        val bucket = buckets.getOrPut(host) { Bucket(capacity.toDouble(), nowMillis) }
        refill(bucket, nowMillis)

        if (bucket.tokens >= 1.0) {
            bucket.tokens -= 1.0
            return RateDecision(RateOutcome.GRANTED, bucket.tokens)
        }
        return RateDecision(RateOutcome.THROTTLED, bucket.tokens)
    }

    /** 按流逝时间回补，回补后不超过容量；长时间闲置也不会攒出超过桶容量的令牌。 */
    private fun refill(bucket: Bucket, nowMillis: Long) {
        val elapsedSec = ((nowMillis - bucket.lastMillis).coerceAtLeast(0L)) / 1000.0
        val refilled = bucket.tokens + elapsedSec * refillPerSec
        bucket.tokens = if (refilled > capacity) capacity.toDouble() else refilled
        bucket.lastMillis = nowMillis
    }

    /** 当前在册桶数，供巡检对账；不含被拒的空白主机。 */
    fun bucketCount(): Int = buckets.size
}
