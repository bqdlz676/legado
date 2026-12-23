package io.legado.app.core.host.chapterprefetch

/**
 * 预取统计只读快照（不可变，外部观测用）。
 *
 * @property issued 累计派发的预取候选条数。
 * @property skipped 累计被跳过（放弃预取）的条数。
 * @property jumps 累计触发跳章重建窗口的次数。
 */
data class PrefetchStatsSnapshot(
    val issued: Int,
    val skipped: Int,
    val jumps: Int,
)

/**
 * 预取累计计数器（W565 · 纯内存，不参与调度判定）。
 *
 * 口径：issued = Host 产出候选条目总数；skipped = 明确放弃的条目数；jumps = 跳章次数。
 * 计数均只增不减；[merge] 满足结合律，可并行分片统计后合并还原总量。
 */
class PrefetchStats(
    issued: Int = 0,
    skipped: Int = 0,
    jumps: Int = 0,
) {

    var issued: Int = issued
        private set

    var skipped: Int = skipped
        private set

    var jumps: Int = jumps
        private set

    /** 累加派发候选数；入参负值按 0 处理，避免误传回退计数。 */
    fun bump(n: Int = 1) {
        issued += n.coerceAtLeast(0)
    }

    /** 累加跳过数；入参负值按 0 处理。 */
    fun skipped(n: Int = 1) {
        skipped += n.coerceAtLeast(0)
    }

    /** 累加跳章次数；入参负值按 0 处理。 */
    fun jump(n: Int = 1) {
        jumps += n.coerceAtLeast(0)
    }

    /** 与另一组统计合并：三计数分别相加，返回一个新的计数器（不改写自身与入参）。 */
    fun merge(other: PrefetchStats): PrefetchStats = PrefetchStats(
        issued = issued + other.issued,
        skipped = skipped + other.skipped,
        jumps = jumps + other.jumps,
    )

    /** 导出不可变快照：键值稳定，供后续接线观测打点。 */
    fun snapshot(): PrefetchStatsSnapshot = PrefetchStatsSnapshot(
        issued = issued,
        skipped = skipped,
        jumps = jumps,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PrefetchStats = PrefetchStats()
    }
}
