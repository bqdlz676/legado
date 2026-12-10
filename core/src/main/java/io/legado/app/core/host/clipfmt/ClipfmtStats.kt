package io.legado.app.core.host.clipfmt

/**
 * 引用格式只读累计统计：事件总数、放行、元信息降级、空正文、非法输入、
 * 已拼装成品数、累计缺失元信息项数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 元信息齐全且正文非空、正常放行的次数。
 * @property degraded 正文非空但元信息有缺失、走占位兜底的次数。
 * @property empty 正文为空的次数。
 * @property failed 页码为负等非法输入的次数。
 * @property formatted 实际产出四套成品的次数。
 * @property metaMissing 累计缺失的元信息项数（书名 / 作者 / 章节各计一次）。
 */
data class ClipfmtStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val formatted: Long,
    val metaMissing: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: ClipfmtStats = ClipfmtStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "ready" to ready.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "failed" to failed.toInt(),
        "formatted" to formatted.toInt(),
        "metaMissing" to metaMissing.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ClipfmtStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var formatted = 0L
    private var metaMissing = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次元信息降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空正文。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次成品拼装。 */
    fun recordFormatted() {
        formatted++
    }

    /** 按项数登记缺失的元信息。 */
    fun recordMetaMissing(items: Int) {
        metaMissing += items
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ClipfmtStats =
        ClipfmtStats(events, ready, degraded, empty, failed, formatted, metaMissing)
}
