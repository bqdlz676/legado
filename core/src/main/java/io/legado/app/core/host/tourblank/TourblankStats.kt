package io.legado.app.core.host.tourblank

/**
 * 引导空态只读累计统计：事件总数、被拒数、非法数、三类空态裁决次数。
 *
 * 为什么独立于文案口径：统计只做累计上报，不参与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改空态规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 非法输入（未挂载缺目标标识）的事件数
 * @param none 裁决为「无引导」的次数
 * @param completed 裁决为「已完成」的次数
 * @param unmounted 裁决为「目标未挂载」的次数
 */
data class TourblankStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val none: Long,
    val completed: Long,
    val unmounted: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: TourblankStats = TourblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "none" to none.toInt(),
        "completed" to completed.toInt(),
        "unmounted" to unmounted.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TourblankStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var none = 0L
    private var completed = 0L
    private var unmounted = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次「无引导」裁决。 */
    fun recordNone() {
        none++
    }

    /** 登记一次「已完成」裁决。 */
    fun recordCompleted() {
        completed++
    }

    /** 登记一次「目标未挂载」裁决。 */
    fun recordUnmounted() {
        unmounted++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TourblankStats = TourblankStats(events, rejected, invalid, none, completed, unmounted)
}
