package io.legado.app.core.host.transstack

/**
 * 译文栈只读累计统计：入栈次数、就绪次数、降级次数、首选译文次数、去重条数、
 * 并列次数、空栈次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与排序与去重判定；两个口径分开，
 * 避免「为了统计好看」反过来改合并规则。
 *
 * @property pushes 发起的入栈次数（复位不计）。
 * @property ready 无去重无并列的次数。
 * @property degraded 存在去重或并列的次数。
 * @property winners 产生首选译文的次数。
 * @property deduped 累计被剔除的重复文本条数。
 * @property ties 前两名并列的次数。
 * @property empty 无候选入栈的次数。
 * @property invalid 输入被判定非法的次数。
 */
data class TransstackStats(
    val pushes: Long,
    val ready: Long,
    val degraded: Long,
    val winners: Long,
    val deduped: Long,
    val ties: Long,
    val empty: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：八项计数全部归零。 */
        val Empty: TransstackStats = TransstackStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "pushes" to pushes.toInt(),
        "ready" to ready.toInt(),
        "degraded" to degraded.toInt(),
        "winners" to winners.toInt(),
        "deduped" to deduped.toInt(),
        "ties" to ties.toInt(),
        "empty" to empty.toInt(),
        "invalid" to invalid.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TransstackStatsRecorder {

    private var pushes = 0L
    private var ready = 0L
    private var degraded = 0L
    private var winners = 0L
    private var deduped = 0L
    private var ties = 0L
    private var empty = 0L
    private var invalid = 0L

    /** 登记一次入栈请求。 */
    fun recordPush() {
        pushes++
    }

    /** 登记一次就绪入栈。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次降级入栈。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次首选译文产生。 */
    fun recordWinner() {
        winners++
    }

    /** 登记一条被剔除的重复文本。 */
    fun recordDeduped() {
        deduped++
    }

    /** 登记一次前两名并列。 */
    fun recordTie() {
        ties++
    }

    /** 登记一次空栈。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TransstackStats = TransstackStats(
        pushes,
        ready,
        degraded,
        winners,
        deduped,
        ties,
        empty,
        invalid,
    )
}
