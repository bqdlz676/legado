package io.legado.app.ui.map.fallback

/**
 * 兜底可观测计数（纯内存，不接持久化）。
 *
 * 口径（供触发率 / 恢复率 / 掉线率换算）：
 *  - [triggerCount]：进入水墨兜底的累计次数；
 *  - [recoveryCount]：自动回到 3D 的累计次数；
 *  - [probeCount]：探活总次数，掉线率 = 失败次数 / 探活总次数；
 *  - [failureCount]：探活失败累计次数；
 *  - [consecutiveFailureCount]：当前兜底段内连续失败次数，恢复或再次触发后清零。
 *
 * 计数只经记录方法写入，对外暴露不可变快照，避免读取方绕开口径改表。
 */
class MapFallbackMetrics {

    @Volatile
    private var triggerCount: Int = 0

    @Volatile
    private var recoveryCount: Int = 0

    @Volatile
    private var probeCount: Int = 0

    @Volatile
    private var failureCount: Int = 0

    @Volatile
    private var consecutiveFailureCount: Int = 0

    @Volatile
    private var exceptionCount: Int = 0

    /** 记一次探活。 */
    fun recordProbe() {
        probeCount += 1
    }

    /** 记一次探活抛错（崩溃率观测口径）：按不可用收口，异常单独计数不混入普通失败。 */
    fun recordException() {
        exceptionCount += 1
    }

    /** 记一次切入兜底：连续失败段清零重新起算。 */
    fun recordTrigger() {
        triggerCount += 1
        consecutiveFailureCount = 0
    }

    /** 记一次恢复 3D：连续失败段清零。 */
    fun recordRecovery() {
        recoveryCount += 1
        consecutiveFailureCount = 0
    }

    /** 记一次探活失败：累计与连续段各加一。 */
    fun recordFailure() {
        failureCount += 1
        consecutiveFailureCount += 1
    }

    /** 当前计数不可变快照。 */
    fun snapshot(): MapFallbackMetricsSnapshot = MapFallbackMetricsSnapshot(
        triggerCount = triggerCount,
        recoveryCount = recoveryCount,
        probeCount = probeCount,
        failureCount = failureCount,
        consecutiveFailureCount = consecutiveFailureCount,
        exceptionCount = exceptionCount,
    )
}

/** 计数快照纯数据；字段与 [MapFallbackMetrics] 记录口径一一对应。 */
data class MapFallbackMetricsSnapshot(
    val triggerCount: Int,
    val recoveryCount: Int,
    val probeCount: Int,
    val failureCount: Int,
    val consecutiveFailureCount: Int,
    val exceptionCount: Int,
)
