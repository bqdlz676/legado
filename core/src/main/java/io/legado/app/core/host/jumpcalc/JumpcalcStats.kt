package io.legado.app.core.host.jumpcalc

/**
 * 跳转计算只读累计统计：计算次数、钳位次数、非法次数、最近一次时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与换算公式；两个口径分开，
 * 避免「为了统计好看」反过来改换算判定。
 *
 * @property computed 计算次数。
 * @property clamped 滑动条越界被钳位的次数。
 * @property invalid 章节总数被判定非法的次数。
 * @property lastStamp 最近一次计算注入的时间戳；从未计算时为 0。
 */
data class JumpcalcStats(
    val computed: Long,
    val clamped: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: JumpcalcStats = JumpcalcStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "computed" to computed,
        "clamped" to clamped,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class JumpcalcStatsRecorder {

    private var computed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次计算。 */
    fun recordComputed(nowMs: Long) {
        computed++
        lastStamp = nowMs
    }

    /** 登记一次滑动条钳位。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次非法章节总数。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): JumpcalcStats = JumpcalcStats(
        computed,
        clamped,
        invalid,
        lastStamp,
    )
}
