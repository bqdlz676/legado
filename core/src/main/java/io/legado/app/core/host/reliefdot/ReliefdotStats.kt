package io.legado.app.core.host.reliefdot

/**
 * 点阵判定只读累计统计：检查次数、三类异常次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与类别划分与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property gauges 检查次数。
 * @property noGrid 行列缺失次数。
 * @property noDot 点径为 0 次数。
 * @property crowded 需缩点次数。
 * @property invalid 参数非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class ReliefdotStats(
    val gauges: Long,
    val noGrid: Long,
    val noDot: Long,
    val crowded: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: ReliefdotStats = ReliefdotStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "gauges" to gauges,
        "noGrid" to noGrid,
        "noDot" to noDot,
        "crowded" to crowded,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReliefdotStatsRecorder {

    private var gauges = 0L
    private var noGrid = 0L
    private var noDot = 0L
    private var crowded = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordGauge(nowMs: Long) {
        gauges++
        lastStamp = nowMs
    }

    /** 登记一次行列缺失。 */
    fun recordNoGrid() {
        noGrid++
    }

    /** 登记一次点径为 0。 */
    fun recordNoDot() {
        noDot++
    }

    /** 登记一次需缩点。 */
    fun recordCrowded() {
        crowded++
    }

    /** 登记一次参数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReliefdotStats = ReliefdotStats(
        gauges,
        noGrid,
        noDot,
        crowded,
        invalid,
        lastStamp,
    )
}
