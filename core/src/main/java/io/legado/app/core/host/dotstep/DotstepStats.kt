package io.legado.app.core.host.dotstep

/**
 * 间距判定只读累计统计：检查次数、空态次数、未定点径次数、粘连次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与类别划分与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property gauges 检查次数。
 * @property empty 点距缺失次数。
 * @property noDot 点径为 0 次数。
 * @property touched 粘连次数。
 * @property invalid 参数非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class DotstepStats(
    val gauges: Long,
    val empty: Long,
    val noDot: Long,
    val touched: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: DotstepStats = DotstepStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "gauges" to gauges,
        "empty" to empty,
        "noDot" to noDot,
        "touched" to touched,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DotstepStatsRecorder {

    private var gauges = 0L
    private var empty = 0L
    private var noDot = 0L
    private var touched = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordGauge(nowMs: Long) {
        gauges++
        lastStamp = nowMs
    }

    /** 登记一次点距缺失。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次点径为 0。 */
    fun recordNoDot() {
        noDot++
    }

    /** 登记一次粘连。 */
    fun recordTouched() {
        touched++
    }

    /** 登记一次参数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DotstepStats = DotstepStats(
        gauges,
        empty,
        noDot,
        touched,
        invalid,
        lastStamp,
    )
}
