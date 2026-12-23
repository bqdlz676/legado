package io.legado.app.core.sourcescore.rank

/**
 * 排名结果回执：入选榜单 + 剔除留痕，纯数据。
 *
 * @param accepted 入选条目，已按总分降序、同分按源名升序排定
 * @param dropped 被剔除条目及原因留痕
 * @param threshold 本次达标阈值（边界：总分等于阈值视为达标）
 */
data class RankReport(
    val accepted: List<SourceEntry>,
    val dropped: List<DroppedEntry>,
    val threshold: Double,
) {

    /** 入选条数。 */
    val acceptedCount: Int get() = accepted.size

    /** 剔除条数。 */
    val droppedCount: Int get() = dropped.size

    /**
     * 按原因统计剔除条数；返回键为原因、值为条数，便于上层分组展示处置。
     */
    fun droppedByReason(): Map<RankReason, Int> =
        dropped.groupingBy { it.reason }.eachCount()
}
