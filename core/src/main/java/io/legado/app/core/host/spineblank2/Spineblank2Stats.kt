package io.legado.app.core.host.spineblank2

/**
 * 书脊空态只读累计统计：事件总数、就绪数、窄脊降级数、空书名数、字号失败数。
 *
 * 为什么独立于裁决口径：统计只做累计上报，不参与文案键判定；两个口径分开，
 * 避免「为了统计好看」反过来改空态规则。
 *
 * @param events 进入宿主的事件总数
 * @param ready 三项齐备落就绪态的次数
 * @param degraded 书脊过窄落降级态的次数
 * @param empty 书名为空落空态的次数
 * @param failed 字号越界落失败态的次数
 */
data class Spineblank2Stats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: Spineblank2Stats = Spineblank2Stats(0, 0, 0, 0, 0)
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
class Spineblank2StatsRecorder {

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

    /** 登记一次窄脊降级裁决。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空书名裁决。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次字号失败裁决。 */
    fun recordFailed() {
        failed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Spineblank2Stats = Spineblank2Stats(events, ready, degraded, empty, failed)
}
