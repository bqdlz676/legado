package io.legado.app.core.lexicon.skeleton

/**
 * 骨架 / 缺口统计快照：总卷数、入账书数、缺口条数、按缺口类别计数。
 *
 * 为什么统计独立成件：目录树与检索门面不承担对账口径；上层（书架概览 / 数据自检）只读本快照，
 * 不反扫两张索引。计数在装配时一次性凝固，后续索引改动不回写本快照。
 *
 * @property totalVolumes 骨架卷 / 篇 / 回总条数。
 * @property enteredBooks 骨架在册书数。
 * @property gapCount 缺口记录总条数。
 * @property byReason 按缺口类别计数；类别名原样保留原表写法，未在册的类别取 0。
 */
data class SkeletonStats(
    val totalVolumes: Int,
    val enteredBooks: Int,
    val gapCount: Int,
    val byReason: Map<String, Int>,
) {
    /** 取某类别计数；未出现的类别返 0，不抛。 */
    fun countFor(reason: String): Int = byReason[reason] ?: 0

    companion object {
        /** 缺口五类口径：与 book_gaps.tsv reason 列对齐；新增类别先回源本表再扩。 */
        val REASONS: List<String> = listOf(
            "缺卷",
            "缺页",
            "残文",
            "卷次跳号",
            "卷目与正文不符",
        )

        /** 由两张索引装配统计快照；空表全 0，不抛。 */
        fun build(skeleton: SkeletonIndex, gaps: GapIndex): SkeletonStats {
            val reasons = LinkedHashMap<String, Int>()
            gaps.books().forEach { book ->
                gaps.gapsOf(book).forEach { gap ->
                    reasons[gap.reason] = (reasons[gap.reason] ?: 0) + 1
                }
            }
            return SkeletonStats(
                totalVolumes = skeleton.totalVolumes(),
                enteredBooks = skeleton.books().size,
                gapCount = reasons.values.sum(),
                byReason = reasons,
            )
        }
    }
}
