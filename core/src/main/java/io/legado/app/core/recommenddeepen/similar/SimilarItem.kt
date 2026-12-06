package io.legado.app.core.recommenddeepen.similar

/**
 * 推荐候选画像：标签权重表 + 作者 + 分类。纯 JVM 不可变，零平台依赖。
 *
 * 为什么作者 / 分类允许空白而 id 不允许：标签向量缺失时降级走作者 + 分类匹配，
 * 任一侧资料不全是常态，匹配件按「非空才参与比对」收口；id 是回执回源定位键，
 * 空白无法对账，构造期拒绝。
 *
 * @param id 候选唯一标识；非空白，回执与留痕按此键回源。
 * @param author 作者署名；可空白，空白表示作者资料缺失。
 * @param category 分类标识；可空白，空白表示分类资料缺失。
 * @param tagWeights 标签 → 权重；权重 ≤0 的键在归一化时丢弃，不参与余弦。
 */
data class SimilarItem(
    val id: String,
    val author: String,
    val category: String,
    val tagWeights: Map<String, Double>,
) {
    init {
        // 空白 id 无法在回执 / 留痕中回源，构造期拒绝；与既有 recommend 候选键同口径。
        require(id.isNotBlank()) { "SimilarItem.id 禁空白: [$id]" }
    }

    /** 是否持有可用标签：至少一个权重为正的标签；全 0 / 空表一律视为缺标签。 */
    fun hasTags(): Boolean = tagWeights.any { it.value > 0.0 }

    /** 归一化前的原始标签键集；供共享标签计数与调试留痕使用。 */
    fun tagKeys(): Set<String> = tagWeights.keys
}
