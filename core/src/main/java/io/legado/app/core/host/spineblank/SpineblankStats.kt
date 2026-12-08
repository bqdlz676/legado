package io.legado.app.core.host.spineblank

/**
 * 空态裁决只读累计统计：事件总数、空架数、窄屏数、半径非法数、就绪数。
 *
 * 为什么独立于裁决口径：统计只做累计上报，不参与文案键判定；两个口径分开，
 * 避免「为了统计好看」反过来改空态规则。
 *
 * @param events 进入宿主的事件总数
 * @param empty 书脊为零落空架态的次数
 * @param narrow 屏宽不足落降级态的次数
 * @param invalidRadius 弧半径非正落失败态的次数
 * @param ready 三项齐备落就绪态的次数
 */
data class SpineblankStats(
    val events: Long,
    val empty: Long,
    val narrow: Long,
    val invalidRadius: Long,
    val ready: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SpineblankStats = SpineblankStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，呈现层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "empty" to empty.toInt(),
        "narrow" to narrow.toInt(),
        "invalidRadius" to invalidRadius.toInt(),
        "ready" to ready.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SpineblankStatsRecorder {

    private var events = 0L
    private var empty = 0L
    private var narrow = 0L
    private var invalidRadius = 0L
    private var ready = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次空架裁决。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次窄屏裁决。 */
    fun recordNarrow() {
        narrow++
    }

    /** 登记一次半径非法裁决。 */
    fun recordInvalidRadius() {
        invalidRadius++
    }

    /** 登记一次就绪裁决。 */
    fun recordReady() {
        ready++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SpineblankStats = SpineblankStats(events, empty, narrow, invalidRadius, ready)
}
