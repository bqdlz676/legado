package io.legado.app.core.host.dictmerge

/**
 * 释义合并只读累计统计：合并次数、保留条数、去重剔除条数、涉及来源数、空输入次数、
 * 非法输入次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与去重规则；两个口径分开，
 * 避免「为了统计好看」反过来改合并顺序。
 *
 * @property combines 进入合并的次数。
 * @property kept 累计保留条数。
 * @property dropped 累计被去重剔除条数。
 * @property sources 合并结果涉及的来源数。
 * @property empty 输入为空的次数。
 * @property invalid 输入被判定非法的次数。
 */
data class DictmergeStats(
    val combines: Long,
    val kept: Long,
    val dropped: Long,
    val sources: Long,
    val empty: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: DictmergeStats = DictmergeStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "combines" to combines,
        "kept" to kept,
        "dropped" to dropped,
        "sources" to sources,
        "empty" to empty,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DictmergeStatsRecorder {

    private var combines = 0L
    private var kept = 0L
    private var dropped = 0L
    private var sources = 0L
    private var empty = 0L
    private var invalid = 0L

    /** 登记一次合并。 */
    fun recordCombine() {
        combines++
    }

    /** 登记一条保留释义。 */
    fun recordKept() {
        kept++
    }

    /** 登记一条被剔除释义。 */
    fun recordDropped() {
        dropped++
    }

    /** 登记一次涉及来源。 */
    fun recordSource() {
        sources++
    }

    /** 登记一次空输入。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DictmergeStats = DictmergeStats(
        combines,
        kept,
        dropped,
        sources,
        empty,
        invalid,
    )
}
