package io.legado.app.core.host.regextest

/**
 * 规则试跑只读累计统计：试跑次数、有命中次数、零命中次数、空输入次数、
 * 语法错误次数、整段匹配次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与规则命中；两个口径分开，
 * 避免「为了统计好看」反过来改命中判定。
 *
 * @property runs 进入试跑的次数。
 * @property hits 至少命中一次的次数。
 * @property noHit 规则可编译但零命中的次数。
 * @property empty 规则或样本为空的次数。
 * @property failed 规则语法错误的次数。
 * @property whole 整段匹配的次数。
 */
data class RegextestStats(
    val runs: Long,
    val hits: Long,
    val noHit: Long,
    val empty: Long,
    val failed: Long,
    val whole: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: RegextestStats = RegextestStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "runs" to runs.toInt(),
        "hits" to hits.toInt(),
        "noHit" to noHit.toInt(),
        "empty" to empty.toInt(),
        "failed" to failed.toInt(),
        "whole" to whole.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class RegextestStatsRecorder {

    private var runs = 0L
    private var hits = 0L
    private var noHit = 0L
    private var empty = 0L
    private var failed = 0L
    private var whole = 0L

    /** 登记一次试跑进入。 */
    fun recordRun() {
        runs++
    }

    /** 登记一次有命中。 */
    fun recordHit() {
        hits++
    }

    /** 登记一次零命中。 */
    fun recordNoHit() {
        noHit++
    }

    /** 登记一次空输入。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次语法错误。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次整段匹配。 */
    fun recordWhole() {
        whole++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RegextestStats = RegextestStats(
        runs,
        hits,
        noHit,
        empty,
        failed,
        whole,
    )
}
