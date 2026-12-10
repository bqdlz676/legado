package io.legado.app.core.a2.net2

/** 并发配额决策分支：放行 / 排队 / 排队超时 / 配额耗尽 / 策略非法。 */
enum class BudgetOutcome { GRANTED, QUEUED, TIMED_OUT, QUOTA_EXHAUSTED, INVALID }

/**
 * 一次配额决策结果。
 * @param outcome 分支标记；[waitMillis] 仅 QUEUED / TIMED_OUT 有意义，其余恒 0。
 * @param waitMillis 自排起点等待毫秒；TIMED_OUT 时为已等待时长。
 */
data class BudgetDecision(val outcome: BudgetOutcome, val waitMillis: Long)

/**
 * 并发与配额闸：maxConcurrent 控在飞条数，quota 控累计放行总量，timeoutMillis 控排队容忍。
 * 超并发不拒死，标 queued 排队；排队超过 timeoutMillis 标 timedOut，由上层放弃排队。
 *
 * @param maxConcurrent 在飞请求上限；≤0 策略非法
 * @param quota 本闸累计放行上限；≤0 策略非法
 * @param timeoutMillis 排队容忍毫秒；<0 策略非法
 */
class ConcurrencyBudget(
    val maxConcurrent: Int,
    val quota: Int,
    val timeoutMillis: Long,
) {

    /** 策略是否非法：任一闸位越界即不放行也不排队。 */
    val invalid: Boolean = maxConcurrent <= 0 || quota <= 0 || timeoutMillis < 0

    private var active = 0
    private var grantedTotal = 0
    private var queuedSince: Long? = null

    /**
     * 申请一个并发槽。nowMillis 为单调时钟毫秒，只做差值比较，不挂系统时钟。
     * 排队超时后槽位仍未释放：决策交上层，本层不自动清在飞计数。
     */
    fun acquire(nowMillis: Long): BudgetDecision {
        if (invalid) return BudgetDecision(BudgetOutcome.INVALID, 0L)
        if (grantedTotal >= quota) return BudgetDecision(BudgetOutcome.QUOTA_EXHAUSTED, 0L)
        if (active < maxConcurrent) {
            active++
            grantedTotal++
            queuedSince = null
            return BudgetDecision(BudgetOutcome.GRANTED, 0L)
        }
        val queuedAt = queuedSince
        if (queuedAt == null) {
            queuedSince = nowMillis
            return BudgetDecision(BudgetOutcome.QUEUED, 0L)
        }
        val wait = nowMillis - queuedAt
        return if (wait > timeoutMillis) {
            BudgetDecision(BudgetOutcome.TIMED_OUT, wait)
        } else {
            BudgetDecision(BudgetOutcome.QUEUED, wait)
        }
    }

    /** 释放一个在飞槽；不回补配额，配额只随放行递增。 */
    fun release() {
        if (active > 0) active--
    }

    /** 当前在飞条数，供巡检与测试对账。 */
    fun activeCount(): Int = active

    /** 累计放行条数，供配额耗尽判定对账。 */
    fun grantedCount(): Int = grantedTotal
}
