package io.legado.app.core.a2.ratelimit2

/**
 * 单次取令牌回执：是否放行、当前余量、需等待毫秒、是否被限流。
 *
 * 为什么压成一帧不可变数据：放行判断与余量读数来自同一时刻的桶状态，
 * 拆开读会出现「判断够扣、读出来已被扣走」的错位；回执冻结这次决策的全部结论。
 */
data class Grant(
    val allowed: Boolean,
    val available: Double,
    val waitMs: Long,
    val throttled: Boolean,
)

/**
 * 令牌桶：容量 capacity 与每秒补充 refillPerSec。
 *
 * 容量 ≤0 判 invalid：桶不发放令牌；请求仍照常计数，便于上层巡检配置错误，
 * 而不是让限流在错误配置下静默放行或直接抛异常炸调用方。
 *
 * 为什么用「按经过时长连续补桶」而不是固定窗口计数：固定窗口在边界处会突发翻倍请求，
 * 令牌桶把速率摊到时间轴上，匀速补充、突发受容量封顶，瞬时与长期两路都被管住。
 */
class TokenBucket(
    val capacity: Double,
    val refillPerSec: Double,
    startMs: Long = 0L,
) {

    /** 容量闸是否失效：≤0 不构成合法容量。 */
    val invalid: Boolean = capacity <= 0.0

    private var tokens: Double = if (invalid) 0.0 else capacity
    private var lastMs: Long = startMs

    /**
     * 漂移账：桶满时补进来却接不住的余量累计到此。
     * 为什么留这笔账：满桶丢弃的补充量是「容量与速率不匹配」的偏差信号，
     * 上层据此判断是不是容量给小了；直接扔掉会把这层诊断信息丢掉。
     */
    var drift: Double = 0.0
        private set

    private var requests = 0L
    private var throttled = 0L
    private var totalWaitMs = 0L

    /** 当前余量；invalid 恒 0，避免上层把失效桶当成满桶使用。 */
    fun available(): Double = if (invalid) 0.0 else tokens

    /**
     * 取 requested 个令牌。
     * 先按经过时长补桶，补到容量为止，接不住的部分记 drift；
     * 余额够就扣减放行，不够标 throttled 并回推按当前速率补到目标量所需等待毫秒。
     */
    fun tryConsume(nowMs: Long, requested: Double = 1.0): Grant {
        requests++
        if (invalid) {
            throttled++
            return Grant(allowed = false, available = 0.0, waitMs = -1L, throttled = true)
        }
        refill(nowMs)
        if (requested <= tokens) {
            tokens -= requested
            return Grant(allowed = true, available = tokens, waitMs = 0L, throttled = false)
        }
        throttled++
        val wait = waitMsFor(requested - tokens)
        if (wait >= 0L) totalWaitMs += wait
        return Grant(allowed = false, available = tokens, waitMs = wait, throttled = true)
    }

    /** 按经过时长补桶；时间倒退（nowMs 早于上次结算）按 0 时长处理，不回拨令牌。 */
    private fun refill(nowMs: Long) {
        if (refillPerSec <= 0.0) {
            lastMs = nowMs
            return
        }
        val elapsed = (nowMs - lastMs).coerceAtLeast(0L)
        lastMs = nowMs
        if (elapsed == 0L) return
        val added = elapsed.toDouble() * refillPerSec / 1000.0
        val overflow = tokens + added - capacity
        if (overflow > 0.0) drift += overflow
        tokens = (tokens + added).coerceAtMost(capacity)
    }

    /**
     * 算补够缺口要等多久。
     * 无补充速率时返 -1：等不到，上层应走降级支路而不是拿这个值空等；
     * 用 -1 而不是大数，是为了和「正常等待毫秒」在类型上区分开。
     */
    private fun waitMsFor(shortfall: Double): Long {
        if (refillPerSec <= 0.0) return -1L
        val secs = shortfall / refillPerSec
        val wait = (secs * 1000.0).toLong()
        return if (wait < 0L) 0L else wait
    }

    /** 取当前计数只读快照；invalid 标记按本轮是否失效计入。 */
    fun snapshot(): RateStats = RateStats(
        requests = requests,
        throttled = throttled,
        evicted = 0L,
        drift = drift,
        invalid = if (invalid) 1L else 0L,
        totalWaitMs = totalWaitMs,
    )
}
