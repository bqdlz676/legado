package io.legado.app.core.host.spinecurve

/**
 * 弧形排布只读累计统计：事件总数、被拒数、非法数、钳制数、完成排布次数、落点槽位数。
 *
 * 为什么独立于排布口径：统计只做累计上报，不参与角度与缩放计算；两个口径分开，
 * 避免「为了统计好看」反过来改弧架规则。
 *
 * @param events 进入宿主的事件总数
 * @param rejected 被规则拦截的事件数（本数为零）
 * @param invalid 非法输入（半径非正）的事件数
 * @param clamped 起始角 / 展角被钳制的次数
 * @param laid 成功完成沿弧排布的次数
 * @param slotsPlaced 累计落位的弧上槽位数
 */
data class SpinecurveStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val laid: Long,
    val slotsPlaced: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SpinecurveStats = SpinecurveStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，呈现层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "laid" to laid.toInt(),
        "slotsPlaced" to slotsPlaced.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SpinecurveStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var laid = 0L
    private var slotsPlaced = 0L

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

    /** 登记一次字段钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次成功沿弧排布。 */
    fun recordLaid(slotCount: Int) {
        laid++
        slotsPlaced += slotCount.toLong()
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SpinecurveStats = SpinecurveStats(events, rejected, invalid, clamped, laid, slotsPlaced)
}
