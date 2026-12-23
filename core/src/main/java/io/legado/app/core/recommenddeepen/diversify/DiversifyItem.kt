package io.legado.app.core.recommenddeepen.diversify

/**
 * 待重排候选：标识 + 分类 + 原始分数。纯 JVM 不可变。
 *
 * 为什么分类不允许空白：多样性约束按分类切分连续段，分类缺失会让「同类」判定
 * 失锚；空白分类在构造期拒绝，由上层资料补齐后再进重排件。
 *
 * @param id 候选唯一标识；非空白，回执与留痕按此键回源。
 * @param category 分类标识；非空白，连续段计数的分组键。
 * @param score 原始推荐分数；降序贪心的排序依据，本件不做归一。
 */
data class DiversifyItem(
    val id: String,
    val category: String,
    val score: Double,
) {
    init {
        require(id.isNotBlank()) { "DiversifyItem.id 禁空白: [$id]" }
        require(category.isNotBlank()) { "DiversifyItem.category 禁空白: [$category]" }
    }
}
