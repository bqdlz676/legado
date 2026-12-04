package io.legado.app.core.a2.recommend2

/**
 * 带名次的排名条目。
 *
 * @param position 名次（从 1 起）
 * @param item 对应打分明细
 */
data class RankedRow(
    val position: Int,
    val item: ScoredItem,
)

/**
 * 排序门面：按得分降序稳定排序，同分按标识升序破平。
 *
 * 为什么单独成件：打分引擎只负责分值与分桶，排序口径（降序 + 稳定 + 破平规则）独立在此处；
 * 调整破平规则不牵动加权计算，排序结果可单独复测。
 */
object RankFacade {

    /**
     * 排序比较器：得分降序为先，得分相同按标识字典序升序；抽出复用给名次与分组两条支路。
     */
    fun comparator(): Comparator<ScoredItem> =
        compareByDescending<ScoredItem> { it.score }
            .thenBy { it.id }

    /**
     * 对打分明细 [items] 排名：得分高者在前；得分相同按标识升序；排序保持稳定。
     */
    fun rank(items: List<ScoredItem>): List<ScoredItem> = items.sortedWith(comparator())

    /**
     * 排名并附名次：返回与 [rank] 同序的 [RankedRow] 序列，名次从 1 起。
     */
    fun rankWithPositions(items: List<ScoredItem>): List<RankedRow> =
        rank(items).mapIndexed { index, item -> RankedRow(position = index + 1, item = item) }

    /**
     * 按分桶分组：保持桶内原有排名次序，分组键为桶名，不做跨桶排序。
     */
    fun groupByBucket(items: List<ScoredItem>): Map<String, List<ScoredItem>> =
        items.groupBy { it.bucket }

    /**
     * 取榜首明细；空表返 null，由上层决定冷启动展示口径。
     */
    fun topOf(items: List<ScoredItem>): ScoredItem? = rank(items).firstOrNull()
}
