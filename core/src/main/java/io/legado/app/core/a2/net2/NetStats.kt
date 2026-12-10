package io.legado.app.core.a2.net2

/**
 * 网络计数只读快照：请求 / 重试 / 耗尽 / 排队 / 超时五项。
 * 与缓存快照同口径：不可变一帧，对账不读到半更新的数字。
 */
data class NetStats(
    val requests: Long,
    val retries: Long,
    val exhausted: Long,
    val queued: Long,
    val timedOut: Long,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: NetStats = NetStats(0, 0, 0, 0, 0)
    }
}

/** 可变累加器：决策点就地递增，取 [snapshot] 冻结一帧上报；本层不负责决策。 */
class NetStatsRecorder {

    private var requests = 0L
    private var retries = 0L
    private var exhausted = 0L
    private var queued = 0L
    private var timedOut = 0L

    fun recordRequest() { requests++ }
    fun recordRetry() { retries++ }
    fun recordExhausted() { exhausted++ }
    fun recordQueued() { queued++ }
    fun recordTimedOut() { timedOut++ }

    /** 取当前计数只读快照。 */
    fun snapshot(): NetStats = NetStats(requests, retries, exhausted, queued, timedOut)
}
