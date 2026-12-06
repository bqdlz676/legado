package io.legado.app.core.importer.queue

/**
 * 重试策略：最大尝试次数 + 阶梯退避时长表。
 *
 * 为什么重试要退避：瞬时故障（文件锁占用、I/O 抖动、远端限流）往往需要一点时间自愈；
 * 立刻重打只会把同一故障再撞一遍。阶梯退避让间隔逐次拉长，既给系统恢复窗口，又避免
 * 失败风暴压垮执行器。本层只算「该等多久」，不睡眠、不读时钟；等待由上层调度执行。
 *
 * @param maxAttempts 最大尝试次数；达到即不再重试。
 * @param backoffMs 第 1、2、… 次失败后的退避毫秒数；表短于次数表时末档顺延复用。
 */
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val backoffMs: List<Long> = listOf(1_000, 5_000, 15_000),
)

/**
 * 第 [attempt] 次失败后的退避时长（毫秒）。
 *
 * 超过 [p.maxAttempts] 或序号非法（<1）返回 `null`，表示不再重试；退避表短于次数表时，
 * 末档时长顺延复用，不返回 `null`。
 */
fun delayFor(attempt: Int, p: RetryPolicy): Long? {
    if (attempt < 1 || attempt > p.maxAttempts) return null
    val index = attempt - 1
    return p.backoffMs.getOrNull(index) ?: p.backoffMs.lastOrNull()
}
