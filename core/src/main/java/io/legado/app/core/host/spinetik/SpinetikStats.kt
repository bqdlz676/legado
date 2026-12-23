package io.legado.app.core.host.spinetik

/**
 * 刻字进度只读累计统计：事件总数、刻满数、刻制中数、未起刻数、失败数。
 *
 * 为什么独立于进度口径：统计只做累计上报，不参与已刻字数判定；两个口径分开，
 * 避免「为了统计好看」反过来改进度规则。
 *
 * @param events 进入宿主的事件总数
 * @param ready 进度刻满落就绪态的次数
 * @param degraded 刻制中落降级态的次数
 * @param empty 进度为零落空态的次数
 * @param failed 字册为空或进度越界落失败态的次数
 */
data class SpinetikStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SpinetikStats = SpinetikStats(0, 0, 0, 0, 0)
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
class SpinetikStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次刻满裁决。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次刻制中裁决。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次未起刻裁决。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入裁决。 */
    fun recordFailed() {
        failed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SpinetikStats = SpinetikStats(events, ready, degraded, empty, failed)
}
