package io.legado.app.core.host.excerptcard2

/**
 * 书摘卡片只读累计统计：事件总数、放行装配、截断降级、空摘录、参数失败，
 * 以及累计产出的卡片块数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 正文完整装配、未截断的次数。
 * @property degraded 正文超字数被截断的次数。
 * @property empty 正文为空白、无卡片可装的次数。
 * @property failed 字数上限非法（非正整数）的次数。
 * @property blocksEmitted 历次装配累计产出的卡片块数。
 */
data class Excerptcard2Stats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val blocksEmitted: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: Excerptcard2Stats = Excerptcard2Stats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "ready" to ready.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "failed" to failed.toInt(),
        "blocksEmitted" to blocksEmitted.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class Excerptcard2StatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var blocksEmitted = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次完整放行装配。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次截断降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空摘录。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次参数失败。 */
    fun recordFailed() {
        failed++
    }

    /** 登记本次装配产出的块数。 */
    fun recordBlocks(count: Int) {
        blocksEmitted += count.toLong()
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Excerptcard2Stats =
        Excerptcard2Stats(events, ready, degraded, empty, failed, blocksEmitted)
}
