package io.legado.app.core.host.scribblepath

/**
 * 笔迹路径只读累计统计：分析次数、就绪次数、退化次数、空现场次数、非法次数、
 * 累计剔除冗余点数、累计折线段数。
 *
 * 为什么独立于分析：统计只做累计上报，不参与简化与测速；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @property inspects 发起的路径分析次数（复位不计）。
 * @property ready 现场完整且时间单调的次数。
 * @property degraded 退化现场的次数（点全重合 / 时间倒流 / 时间戳重复）。
 * @property empty 采样点不足两点的次数。
 * @property invalid 输入被判定非法的次数。
 * @property redundantRemoved 累计被剔除的共线冗余点数。
 * @property segments 累计有效折线段数（简化后折点减一）。
 */
data class ScribblepathStats(
    val inspects: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val invalid: Long,
    val redundantRemoved: Long,
    val segments: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: ScribblepathStats = ScribblepathStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "inspects" to inspects,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "invalid" to invalid,
        "redundantRemoved" to redundantRemoved,
        "segments" to segments,
    )
}

/** 可变累加器：分析点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ScribblepathStatsRecorder {

    private var inspects = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var invalid = 0L
    private var redundantRemoved = 0L
    private var segments = 0L

    /** 登记一次路径分析请求。 */
    fun recordInspect() {
        inspects++
    }

    /** 登记一次就绪现场。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次退化现场。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空现场（点不足两点）。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一批被剔除的共线冗余点。 */
    fun recordRedundant(count: Long) {
        redundantRemoved += count
    }

    /** 登记一批有效折线段。 */
    fun recordSegments(count: Long) {
        segments += count
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ScribblepathStats = ScribblepathStats(
        inspects,
        ready,
        degraded,
        empty,
        invalid,
        redundantRemoved,
        segments,
    )
}
