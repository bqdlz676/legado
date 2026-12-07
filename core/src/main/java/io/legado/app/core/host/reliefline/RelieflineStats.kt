package io.legado.app.core.host.reliefline

/**
 * 刻线判定只读累计统计：检查次数、三类异常次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与类别划分与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property gauges 检查次数。
 * @property noLine 线宽为 0 次数。
 * @property noPress 压深为 0 次数。
 * @property pierce 压穿次数。
 * @property invalid 参数非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class RelieflineStats(
    val gauges: Long,
    val noLine: Long,
    val noPress: Long,
    val pierce: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: RelieflineStats = RelieflineStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "gauges" to gauges,
        "noLine" to noLine,
        "noPress" to noPress,
        "pierce" to pierce,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class RelieflineStatsRecorder {

    private var gauges = 0L
    private var noLine = 0L
    private var noPress = 0L
    private var pierce = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordGauge(nowMs: Long) {
        gauges++
        lastStamp = nowMs
    }

    /** 登记一次线宽为 0。 */
    fun recordNoLine() {
        noLine++
    }

    /** 登记一次压深为 0。 */
    fun recordNoPress() {
        noPress++
    }

    /** 登记一次压穿。 */
    fun recordPierce() {
        pierce++
    }

    /** 登记一次参数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RelieflineStats = RelieflineStats(
        gauges,
        noLine,
        noPress,
        pierce,
        invalid,
        lastStamp,
    )
}
