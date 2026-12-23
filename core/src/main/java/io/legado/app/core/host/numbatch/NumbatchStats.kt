package io.legado.app.core.host.numbatch

/**
 * 分批只读累计统计：分批次数、末批未满次数、空总数次数、非法参数次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与批数与缺口换算；两个口径分开，
 * 避免「为了统计好看」反过来改分批判定。
 *
 * @property split 分批次数。
 * @property short 末批未满需补齐的次数。
 * @property empty 总数为空被拒收的次数。
 * @property invalid 容量或起始号非法被拒收的次数。
 * @property lastStamp 最近一次分批注入的时间戳；从未分批时为 0。
 */
data class NumbatchStats(
    val split: Long,
    val short: Long,
    val empty: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: NumbatchStats = NumbatchStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "split" to split,
        "short" to short,
        "empty" to empty,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class NumbatchStatsRecorder {

    private var split = 0L
    private var short = 0L
    private var empty = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次分批。 */
    fun recordSplit(nowMs: Long) {
        split++
        lastStamp = nowMs
    }

    /** 登记一次末批未满。 */
    fun recordShort() {
        short++
    }

    /** 登记一次总数为空。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次参数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NumbatchStats = NumbatchStats(
        split,
        short,
        empty,
        invalid,
        lastStamp,
    )
}
