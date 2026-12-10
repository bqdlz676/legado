package io.legado.app.core.host.dotdepth

/**
 * 压深判定只读累计统计：检查次数、空态次数、压穿次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与类别划分与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property gauges 检查次数。
 * @property empty 压深或纸厚缺失次数。
 * @property pierced 压穿次数。
 * @property invalid 参数非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class DotdepthStats(
    val gauges: Long,
    val empty: Long,
    val pierced: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: DotdepthStats = DotdepthStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。计数为 Int，时间戳保留 Long。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "gauges" to gauges.toInt(),
        "empty" to empty.toInt(),
        "pierced" to pierced.toInt(),
        "invalid" to invalid.toInt(),
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DotdepthStatsRecorder {

    private var gauges = 0L
    private var empty = 0L
    private var pierced = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordGauge(nowMs: Long) {
        gauges++
        lastStamp = nowMs
    }

    /** 登记一次压深或纸厚缺失。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次压穿。 */
    fun recordPierced() {
        pierced++
    }

    /** 登记一次参数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DotdepthStats = DotdepthStats(
        gauges,
        empty,
        pierced,
        invalid,
        lastStamp,
    )
}
