package io.legado.app.core.recommenddeepen.similar

/**
 * 相似度口径标记：标识本轮分数由哪条支路产出。纯标签枚举，不散字符串。
 *
 * 为什么单独收口三态：上层排序与对照回放需要区分「标签方向重合」与「资料缺失
 * 兜底匹配」，二者置信度不同；用枚举把支路固化进回执，避免后续靠字符串猜口径。
 */
enum class SimilarMark {

    /** 双侧均有可用标签：分数来自标签权重加权余弦。 */
    TAG_COSINE,

    /** 至少一侧缺标签：降级走作者 + 分类档案匹配，分数为档案重合口径。 */
    FALLBACK_PROFILE,

    /** 降级支路下作者、分类双侧均无重合：分数 0.0，无可用相似信号。 */
    NO_SIGNAL,
}

/**
 * 单对候选相似度回执。纯 JVM 只读数据。
 *
 * @param a 左侧候选 id
 * @param b 右侧候选 id
 * @param score 相似度分数，恒落 [0,1]
 * @param mark 产出支路标记，见 [SimilarMark]
 * @param sharedTags 共享标签数；档案降级支路为 0
 * @param note 口径说明（含降级原因），恒非空白，供留痕与回放核对
 */
data class SimilarOutcome(
    val a: String,
    val b: String,
    val score: Double,
    val mark: SimilarMark,
    val sharedTags: Int,
    val note: String,
) {
    init {
        // 分数区间由匹配件收口；回执构造期再核一遍，防止上层传越界值污染排序。
        require(score in 0.0..1.0) { "SimilarOutcome.score 越界: $score" }
        require(note.isNotBlank()) { "SimilarOutcome.note 禁空白" }
    }
}
