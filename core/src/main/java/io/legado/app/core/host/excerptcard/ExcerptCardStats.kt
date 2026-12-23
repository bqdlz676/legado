package io.legado.app.core.host.excerptcard

/**
 * 摘录卡片统计只读快照（不可变，外部观测用）。
 *
 * @property built 累计成功渲染的卡片张数。
 * @property truncated 累计正文被截断（追加省略号）的卡片张数。
 * @property rejected 累计校验未通过、被拒的卡片次数。
 */
data class CardStatsSnapshot(
    val built: Int,
    val truncated: Int,
    val rejected: Int,
)

/**
 * 摘录卡片累计计数器（W568 · 纯内存，不参与渲染判定）。
 *
 * 口径：built = Host 产出卡片总数；truncated = 其中正文超上限被截断的张数；
 * rejected = validate 返回非空提示的次数。计数均只增不减。
 *
 * [merge] 满足结合律：(a merge b) merge c 与 a merge (b merge c) 结果一致，
 * 可并行分片统计后再合并还原总量；合并不改写自身与入参。
 */
class ExcerptCardStats(
    built: Int = 0,
    truncated: Int = 0,
    rejected: Int = 0,
) {

    var built: Int = built
        private set

    var truncated: Int = truncated
        private set

    var rejected: Int = rejected
        private set

    /** 累加渲染成功数；入参负值按 0 处理，避免误传回退计数。 */
    fun bumpBuilt(n: Int = 1) {
        built += n.coerceAtLeast(0)
    }

    /** 累加截断数；入参负值按 0 处理。 */
    fun bumpTruncated(n: Int = 1) {
        truncated += n.coerceAtLeast(0)
    }

    /** 累加被拒数；入参负值按 0 处理。 */
    fun bumpRejected(n: Int = 1) {
        rejected += n.coerceAtLeast(0)
    }

    /** 与另一组统计合并：三计数分别相加，返回新的计数器（不改写自身与入参）。 */
    fun merge(other: ExcerptCardStats): ExcerptCardStats = ExcerptCardStats(
        built = built + other.built,
        truncated = truncated + other.truncated,
        rejected = rejected + other.rejected,
    )

    /** 导出不可变快照：字段值冻结，后续 Host 计数增长不影响已返回的快照。 */
    fun snapshot(): CardStatsSnapshot = CardStatsSnapshot(
        built = built,
        truncated = truncated,
        rejected = rejected,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExcerptCardStats = ExcerptCardStats()
    }
}
