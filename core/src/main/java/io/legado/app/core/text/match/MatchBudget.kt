package io.legado.app.core.text.match

/**
 * 单次扫描预算：命中数上限 + 软时限双闸（参数化，不读配置 / 不抛异常 / 不卡死）。
 *
 * 为什么需要：正文里叠词、口语重复会让命中数在极端输入下爆炸；无闸的扫描会拖慢阅读页
 * 翻页。预算到点就截断并打 [MatchBudget.Tracker.truncated] 标记，超出部分不补、不猜，
 * 调用方据此决定是否降档重扫。软时限只在每条命中时回一次时钟，不在字符循环里查表。
 */
data class MatchBudget(
    /** 单次扫描最多保留的命中条数；超出即截断。 */
    val maxHits: Int = DEFAULT_MAX_HITS,
    /** 软时限毫秒；到点即截断，实际耗时允许越过少许（下一条命中检查时才收手）。 */
    val softLimitMillis: Long = DEFAULT_SOFT_LIMIT_MILLIS,
) {

    companion object {
        /** 默认命中上限：万级词条在普通章节段上的安全余量。 */
        const val DEFAULT_MAX_HITS: Int = 2_000

        /** 默认软时限：翻页链路可接受的单趟扫描开销。 */
        const val DEFAULT_SOFT_LIMIT_MILLIS: Long = 50

        val Default: MatchBudget = MatchBudget()

        /** 纳秒 / 毫秒换算常数：软时限 elapsed 口径统一在此。 */
        const val NANOS_PER_MILLIS: Long = 1_000_000
    }

    /** 一趟扫描的计数器；每次 [TermIndex.scan] 新建，不跨趟复用，避免计数串味。 */
    class Tracker(private val budget: MatchBudget) {

        private val startNanos: Long = System.nanoTime()

        /** 已计入的命中条数。 */
        var hits: Int = 0
            private set

        /** 预算是否被触发截断；未超限恒为 false。 */
        var truncated: Boolean = false
            private set

        /** 双闸任一命中即收手；调用方据此中断循环，不在这里抛异常。 */
        fun shouldStop(): Boolean =
            hits >= budget.maxHits || elapsedMillis() >= budget.softLimitMillis

        /** 登记一条命中；先判闸再登记，保留条数不超上限。 */
        fun noteHit() {
            hits++
        }

        /** 循环退出时回写截断标记；重复调用幂等。 */
        fun markTruncated() {
            truncated = true
        }

        private fun elapsedMillis(): Long =
            (System.nanoTime() - startNanos) / NANOS_PER_MILLIS
    }

    /** 为一趟扫描开新计数器。 */
    fun newTracker(): Tracker = Tracker(this)
}
