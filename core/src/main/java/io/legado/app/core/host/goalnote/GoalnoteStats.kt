package io.legado.app.core.host.goalnote

/**
 * 复盘要素只读累计统计：事件总数、非法数、钳制数、提交轮次、上升周数、下降周数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与环比计算；两个口径分开，
 * 避免「为了统计好看」反过来改复盘规则。
 *
 * @param events 进入状态机的事件总数
 * @param invalid 非法输入（负数）的事件数
 * @param clamped 字段被钳制到上界的次数
 * @param submitted 完成提交的轮次
 * @param upWeeks 判定为上升的轮次
 * @param downWeeks 判定为下降的轮次
 */
data class GoalnoteStats(
    val events: Long,
    val invalid: Long,
    val clamped: Long,
    val submitted: Long,
    val upWeeks: Long,
    val downWeeks: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: GoalnoteStats = GoalnoteStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "submitted" to submitted.toInt(),
        "upWeeks" to upWeeks.toInt(),
        "downWeeks" to downWeeks.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GoalnoteStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var submitted = 0L
    private var upWeeks = 0L
    private var downWeeks = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次字段钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一轮提交完成。 */
    fun recordSubmitted() {
        submitted++
    }

    /** 登记一次上升走向。 */
    fun recordUp() {
        upWeeks++
    }

    /** 登记一次下降走向。 */
    fun recordDown() {
        downWeeks++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalnoteStats = GoalnoteStats(events, invalid, clamped, submitted, upWeeks, downWeeks)
}
