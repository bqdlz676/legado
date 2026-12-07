package io.legado.app.core.host.numbrand

/**
 * 烫印排版只读累计统计：排版次数、缩印次数、空位数次数、非法字号次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与宽度与起始 x 换算；两个口径分开，
 * 避免「为了统计好看」反过来改排版判定。
 *
 * @property laidOut 排版次数。
 * @property shrunk 超版心缩印次数。
 * @property empty 位数为空被拒收的次数。
 * @property invalid 字号非法被拒收的次数。
 * @property lastStamp 最近一次排版注入的时间戳；从未排版时为 0。
 */
data class NumbrandStats(
    val laidOut: Long,
    val shrunk: Long,
    val empty: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: NumbrandStats = NumbrandStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "laidOut" to laidOut,
        "shrunk" to shrunk,
        "empty" to empty,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class NumbrandStatsRecorder {

    private var laidOut = 0L
    private var shrunk = 0L
    private var empty = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次排版。 */
    fun recordLayout(nowMs: Long) {
        laidOut++
        lastStamp = nowMs
    }

    /** 登记一次超版心缩印。 */
    fun recordShrunk() {
        shrunk++
    }

    /** 登记一次位数为空。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次字号非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NumbrandStats = NumbrandStats(
        laidOut,
        shrunk,
        empty,
        invalid,
        lastStamp,
    )
}
