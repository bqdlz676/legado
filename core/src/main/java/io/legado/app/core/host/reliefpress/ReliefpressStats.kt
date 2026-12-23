package io.legado.app.core.host.reliefpress

/**
 * 压力判定只读累计统计：检查次数、两类异常次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与类别划分与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property gauges 检查次数。
 * @property noPressure 未施压次数。
 * @property over 过压次数。
 * @property invalid 参数非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class ReliefpressStats(
    val gauges: Long,
    val noPressure: Long,
    val over: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: ReliefpressStats = ReliefpressStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "gauges" to gauges,
        "noPressure" to noPressure,
        "over" to over,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReliefpressStatsRecorder {

    private var gauges = 0L
    private var noPressure = 0L
    private var over = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordGauge(nowMs: Long) {
        gauges++
        lastStamp = nowMs
    }

    /** 登记一次未施压。 */
    fun recordNoPressure() {
        noPressure++
    }

    /** 登记一次过压。 */
    fun recordOver() {
        over++
    }

    /** 登记一次参数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReliefpressStats = ReliefpressStats(
        gauges,
        noPressure,
        over,
        invalid,
        lastStamp,
    )
}
