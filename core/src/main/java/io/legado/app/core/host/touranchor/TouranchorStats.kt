package io.legado.app.core.host.touranchor

/**
 * 气泡锚点只读累计统计：事件总数、被拒数、非法数、退化次数、四向择位次数。
 *
 * 为什么独立于择位口径：统计只做累计上报，不参与方位计算；两个口径分开，
 * 避免「为了统计好看」反过来改择位规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 非法输入（负尺寸 / 屏尺寸非正）的事件数
 * @param clamped 目标被屏边界钳位的帧数
 * @param degraded 四向放不下退化为居中的次数
 * @param top 择位上方的次数
 * @param bottom 择位下方的次数
 * @param left 择位左方的次数
 * @param right 择位右方的次数
 */
data class TouranchorStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val degraded: Long,
    val top: Long,
    val bottom: Long,
    val left: Long,
    val right: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: TouranchorStats = TouranchorStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "degraded" to degraded.toInt(),
        "top" to top.toInt(),
        "bottom" to bottom.toInt(),
        "left" to left.toInt(),
        "right" to right.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TouranchorStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var degraded = 0L
    private var top = 0L
    private var bottom = 0L
    private var left = 0L
    private var right = 0L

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

    /** 登记一次目标钳位。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次退化居中。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次上方择位。 */
    fun recordTop() {
        top++
    }

    /** 登记一次下方择位。 */
    fun recordBottom() {
        bottom++
    }

    /** 登记一次左方择位。 */
    fun recordLeft() {
        left++
    }

    /** 登记一次右方择位。 */
    fun recordRight() {
        right++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TouranchorStats = TouranchorStats(
        events,
        rejected,
        invalid,
        clamped,
        degraded,
        top,
        bottom,
        left,
        right,
    )
}
