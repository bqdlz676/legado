package io.legado.app.core.host.dictstack

/**
 * 释义栈只读累计统计：合并次数、去重条数、来源数、脏条目数、并入条数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与排序与去重；两个口径分开，
 * 避免「为了统计好看」反过来改合并规则。
 *
 * @property pushes 触发的合并次数（追加与批量压入均计）。
 * @property deduped 被释义去重剔除的条数。
 * @property sources 当前序列去重来源数。
 * @property rejected 被剔除的脏条目数。
 * @property merged 多源并入同一释义序列的次数（预留同口径字段）。
 */
data class DictstackStats(
    val pushes: Long,
    val deduped: Long,
    val sources: Long,
    val rejected: Long,
    val merged: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: DictstackStats = DictstackStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "pushes" to pushes,
        "deduped" to deduped,
        "sources" to sources,
        "rejected" to rejected,
        "merged" to merged,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DictstackStatsRecorder {

    private var pushes = 0L
    private var deduped = 0L
    private var sources = 0L
    private var rejected = 0L
    private var merged = 0L

    /** 登记一次合并。 */
    fun recordPush() {
        pushes++
    }

    /** 登记一次去重剔除。 */
    fun recordDeduped() {
        deduped++
    }

    /** 登记当前来源数（覆盖式记录最后一帧）。 */
    fun recordSources(count: Int) {
        sources = count.toLong()
    }

    /** 登记一次脏条目剔除。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次多源并入。 */
    fun recordMerged() {
        merged++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DictstackStats = DictstackStats(
        pushes,
        deduped,
        sources,
        rejected,
        merged,
    )
}
