package io.legado.app.core.a2.ratelimit2

/**
 * 限流计数只读快照：请求数、被限流数、回收桶数、漂移账、非法配置数、等待总账。
 *
 * 为什么用不可变快照：计数在各桶内持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照冻结一帧，限流占比与平均等待都基于同一帧数字对账。
 */
data class RateStats(
    val requests: Long,
    val throttled: Long,
    val evicted: Long,
    val drift: Double,
    val invalid: Long,
    val totalWaitMs: Long,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段；新建限流器先以此为底。 */
        val Empty: RateStats = RateStats(0, 0, 0, 0.0, 0, 0)
    }

    /**
     * 平均等待毫秒。
     * 分母只取被限流的请求：未限流请求等待为 0，混进分母会把均值稀释失真，
     * 上层要看的是「被挡那次到底等多久」，不是全体请求的平均体感。
     */
    val avgWaitMs: Double
        get() = if (throttled == 0L) 0.0 else totalWaitMs.toDouble() / throttled

    /** 限流占比：上层据此判断阈值是否定得过紧、是否需要放宽速率或容量。 */
    val throttleRatio: Double
        get() = if (requests == 0L) 0.0 else throttled.toDouble() / requests
}
