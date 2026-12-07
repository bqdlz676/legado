package io.legado.app.core.host.spinelight

/**
 * 书脊光照只读累计统计：事件总数、就绪数、二次补光降级数、无光空态数、失败数。
 *
 * 为什么独立于光照口径：统计只做累计上报，不参与高光带判定；两个口径分开，
 * 避免「为了统计好看」反过来改光照规则。
 *
 * @param events 进入宿主的事件总数
 * @param ready 单高光覆盖落就绪态的次数
 * @param degraded 需第二次高光落降级态的次数
 * @param empty 亮度为零落空态的次数
 * @param failed 宽度或角度非法落失败态的次数
 */
data class SpinelightStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SpinelightStats = SpinelightStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，呈现层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "ready" to ready.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "failed" to failed.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SpinelightStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次就绪裁决。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次二次补光降级裁决。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次无光裁决。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入裁决。 */
    fun recordFailed() {
        failed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SpinelightStats = SpinelightStats(events, ready, degraded, empty, failed)
}
