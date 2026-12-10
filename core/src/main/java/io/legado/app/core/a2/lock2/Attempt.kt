package io.legado.app.core.a2.lock2

/**
 * 尝试记账：成功清零连续失败段，失败在有效窗口内累加，滑出窗口的失败标记 expired 留痕。
 *
 * 为什么把记账从口令校验里拆出来：失败序列是时序事实，口令判定是语法与策略；
 * 拆层后过期口径只在此处收口，校验层复用同一套窗口，不会两处各算一遍导致漂移。
 */
class AttemptBookkeeper(
    /** 失败计入连续锁定的有效窗口毫秒；窗口外失败不再参与达阈判定。 */
    private val windowMs: Long,
) {

    /** 窗口长度 <0 判 invalid：时间轴构不成合法窗口，调用照常记账留痕供巡检。 */
    val invalid: Boolean = windowMs < 0L

    /** 窗口内尚未过期的失败时刻，按时间先后排列，队首即最旧。 */
    private val failures = mutableListOf<Long>()

    /** 已滑出窗口被标记 expired 的失败累计；不静默丢弃，供回溯长尾尝试。 */
    var expired: Long = 0L
        private set

    /** 成功尝试次数；成功是对失败 streak 的重置信号。 */
    var successes: Long = 0L
        private set

    /** 全部失败尝试次数（含已过期），供平均失败次数对账。 */
    var totalFailures: Long = 0L
        private set

    /** 记一次成功：连续失败段立即清空，成功不累加进失败账；失败账随成功段一并归零。 */
    fun recordSuccess(nowMs: Long) {
        successes++
        failures.clear()
        totalFailures = 0L
    }

    /** 记一次失败：先按当前时刻淘汰窗口外旧失败，再把本次失败入列。 */
    fun recordFailure(nowMs: Long) {
        totalFailures++
        prune(nowMs)
        failures.add(nowMs)
    }

    /** 锁定冷却结束后清段：只清失败序列，不计一次成功，避免重置把成功账抬高。 */
    fun resetStreak() {
        failures.clear()
    }

    /** 窗口内仍有效的连续失败次数；读数时刻即淘汰时刻，避免读数与过期脱节。 */
    fun activeFailures(nowMs: Long): Int {
        prune(nowMs)
        return failures.size
    }

    /** 淘汰窗口外失败：过期一笔记一笔 expired；时钟回拨按 0 时长处理，不回拨序列。 */
    private fun prune(nowMs: Long) {
        if (invalid) return
        while (failures.isNotEmpty() && nowMs - failures.first() > windowMs) {
            failures.removeAt(0)
            expired++
        }
    }
}
