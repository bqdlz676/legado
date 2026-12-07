package io.legado.app.core.host.goalpace

/**
 * 目标配速只读累计统计：事件总数、被拒数、非法数、钳制数、在轨次数、失败态次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与配速换算；两个口径分开，
 * 避免「为了统计好看」反过来改配速规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（未设目标即刷新）
 * @param invalid 非法输入（负数）的事件数
 * @param clamped 目标字段被钳制到上界的次数
 * @param reached 判定为在轨（富余册数非负）的次数
 * @param failed 剩余天数耗尽仍有缺口而进入失败态的次数
 */
data class GoalpaceStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val reached: Long,
    val failed: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: GoalpaceStats = GoalpaceStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "reached" to reached.toInt(),
        "failed" to failed.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GoalpaceStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var reached = 0L
    private var failed = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法输入（负数）。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次目标字段钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次在轨判定。 */
    fun recordReached() {
        reached++
    }

    /** 登记一次失败态判定。 */
    fun recordFailed() {
        failed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalpaceStats = GoalpaceStats(events, rejected, invalid, clamped, reached, failed)
}
