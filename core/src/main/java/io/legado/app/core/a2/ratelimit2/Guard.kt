package io.legado.app.core.a2.ratelimit2

/**
 * 多键限流单次回执：放行与否、等待毫秒、是否限流、本次是否触发了桶回收。
 *
 * 为什么把「本次回收」单独标出来：回收是旁路事件，上层据此判断键空间是否过热、
 * 是否需要把长尾键挪出限流层，而不是只看汇总计数。
 */
data class GuardResult(
    val allowed: Boolean,
    val waitMs: Long,
    val throttled: Boolean,
    val evicted: Boolean,
)

/**
 * 多键限流：每个 key 各自一只令牌桶；桶数超上限按 LRU 回收最久未用桶，标 evicted。
 *
 * 为什么不能用一只全局桶：单键桶无法区分调用源，互不相关的键会互相挤占额度；
 * 但键空间本身无界，来一个新键就开一只桶会让内存随键数膨胀，故加上限并按访问序回收。
 *
 * 容量 ≤0 或桶数上限 ≤0 判 invalid：整机不发放额度，调用照常计数留痕。
 */
class Guard(
    private val capacity: Double,
    private val refillPerSec: Double,
    private val maxBuckets: Int,
) {

    /** 配置闸是否失效：容量非正或桶数上限非正，都不构成合法限流器。 */
    val invalid: Boolean = capacity <= 0.0 || maxBuckets <= 0

    /** 访问序存储：命中即把桶提到队尾，队首即最久未用，回收时先踢队首。 */
    private val buckets = LinkedHashMap<String, TokenBucket>(16, 0.75f, true)

    private var evicted = 0L
    private var invalidCalls = 0L

    /**
     * 为 key 申请 requested 个令牌。
     * 键已存在：直接取桶；键不存在：桶未满则新建，桶满则先回收最久未用桶再新建，
     * 回收动作在回执与汇总计数里各记一笔。
     */
    fun acquire(key: String, nowMs: Long, requested: Double = 1.0): GuardResult {
        if (invalid) {
            invalidCalls++
            return GuardResult(allowed = false, waitMs = -1L, throttled = true, evicted = false)
        }
        var bucket = buckets[key]
        var evictedNow = false
        if (bucket == null) {
            if (buckets.size >= maxBuckets) {
                val eldest = buckets.entries.first()
                buckets.remove(eldest.key)
                evicted++
                evictedNow = true
            }
            bucket = TokenBucket(capacity, refillPerSec, nowMs)
            buckets[key] = bucket
        }
        val grant = bucket.tryConsume(nowMs, requested)
        return GuardResult(
            allowed = grant.allowed,
            waitMs = grant.waitMs,
            throttled = grant.throttled,
            evicted = evictedNow,
        )
    }

    /** 当前在册桶数；invalid 下恒 0。 */
    fun bucketCount(): Int = if (invalid) 0 else buckets.size

    /**
     * 汇总各桶计数出只读快照。
     * 为什么逐桶累加而不是在 Guard 层另记一套：各桶的请求与限流是事实源头，
     * 双层记账一旦漂移就无法对账；汇总只做加法，回收与非法配置记在 Guard 自己账上。
     */
    fun snapshot(): RateStats {
        var requests = 0L
        var throttled = 0L
        var drift = 0.0
        var totalWaitMs = 0L
        for (bucket in buckets.values) {
            val s = bucket.snapshot()
            requests += s.requests
            throttled += s.throttled
            drift += s.drift
            totalWaitMs += s.totalWaitMs
        }
        return RateStats(
            requests = requests,
            throttled = throttled,
            evicted = evicted,
            drift = drift,
            invalid = if (invalid) invalidCalls else 0L,
            totalWaitMs = totalWaitMs,
        )
    }
}
