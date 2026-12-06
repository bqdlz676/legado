package io.legado.app.core.host.readingcubiculum2

/**
 * 卧读间统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Vacant/Resting/Full/Closed 判定）。
 *
 * 口径：
 * 事件总数 = Host 收到的每一条事件；非法数 = 输入含非有限浮点；
 * 钳制数 = 灯光暖度越界被钳回；满员数 = 入住判成 Full 的成功事件；
 * 幂等数 = 连续同参未改状态；成功数 = 被接受并改了状态的事件。
 */
data class Readingcubiculum2Stats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val fullCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "fullCount" to fullCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    /**
     * 计数自增：把 [key] 对应计数 +1，返回新实例（不可变，不就地改）。
     * 未知键不增计数，避免拼写错误静默漏账。
     */
    fun bump(key: String): Readingcubiculum2Stats = when (key) {
        "eventTotal" -> copy(eventTotal = eventTotal + 1)
        "invalidCount" -> copy(invalidCount = invalidCount + 1)
        "clampedCount" -> copy(clampedCount = clampedCount + 1)
        "fullCount" -> copy(fullCount = fullCount + 1)
        "idempotentCount" -> copy(idempotentCount = idempotentCount + 1)
        "successCount" -> copy(successCount = successCount + 1)
        else -> this
    }

    /**
     * 合并两个统计实例：逐键相加。结合律成立——
     * `merge(a, merge(b, c))` 与 `merge(merge(a, b), c)` 各键求和结果相同；
     * [Empty] 为单位元：`merge(Empty, a) == a`。
     */
    fun merge(other: Readingcubiculum2Stats): Readingcubiculum2Stats = copy(
        eventTotal = eventTotal + other.eventTotal,
        invalidCount = invalidCount + other.invalidCount,
        clampedCount = clampedCount + other.clampedCount,
        fullCount = fullCount + other.fullCount,
        idempotentCount = idempotentCount + other.idempotentCount,
        successCount = successCount + other.successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Readingcubiculum2Stats = Readingcubiculum2Stats()
    }
}
