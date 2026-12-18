package io.legado.app.core.feedback

/**
 * 推荐排序纯函数：按生效负反馈（类别 / 作者 / 标签）降低同类权重或过滤；撤销后回升；
 * 无关推荐不受影响；空输入不崩。重复反馈只罚一次，不叠加惩罚。
 */

/** 候选推荐条目（纯 JVM 数据）。 */
data class RecommendItem(
    val id: String,
    val title: String,
    val category: String,
    val author: String,
    val tags: Set<String>,
    val baseScore: Double,
)

/** 重排策略：命中反馈时直接过滤或降权；降权分值为固定惩罚量。 */
data class RerankPolicy(
    val filterMatched: Boolean = false,
    val penalty: Double = 0.5,
)

object FeedbackReranker {

    /**
     * 按生效反馈重排候选。
     *
     * @param items 候选条目，可为空。
     * @param feedbacks 反馈记录，含已撤销项（撤销项不参与降权）。
     * @param policy 过滤 / 降权策略。
     * @return 重排后的条目；空输入返回空列表，不抛异常。
     */
    fun rerank(
        items: List<RecommendItem>,
        feedbacks: List<NegativeFeedbackRecord>,
        policy: RerankPolicy = RerankPolicy(),
    ): List<RecommendItem> {
        if (items.isEmpty()) return emptyList()
        val active = feedbacks.filter { it.status == FeedbackStatus.ACTIVE }

        return items
            .map { item -> item to matchesAny(item, active) }
            .filter { (_, hit) -> !hit || !policy.filterMatched }
            .sortedByDescending { (item, hit) -> effectiveScore(item, hit, policy) }
            .map { it.first }
    }

    /** 条目是否命中任一生效反馈：类别 / 作者 / 标签任一相同即同类。 */
    private fun matchesAny(item: RecommendItem, active: List<NegativeFeedbackRecord>): Boolean =
        active.any { feedback -> matches(feedback, item) }

    private fun matches(feedback: NegativeFeedbackRecord, item: RecommendItem): Boolean {
        if (feedback.category.isNotBlank() && feedback.category == item.category.trim()) return true
        if (feedback.author.isNotBlank() && feedback.author == item.author.trim()) return true
        return feedback.tags.any { it.isNotBlank() && it in item.tags }
    }

    /** 命中条目扣减固定惩罚；未命中保持原始分。排序稳定，同分保留原相对次序。 */
    private fun effectiveScore(item: RecommendItem, hit: Boolean, policy: RerankPolicy): Double =
        if (hit) item.baseScore - policy.penalty else item.baseScore
}
