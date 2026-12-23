package io.legado.app.core.recoreason.explain

/**
 * 待解释候选：标识 + 推荐分 + 自携带理由清单。纯 JVM 不可变。
 *
 * 为什么理由允许为空而 id 不允许：候选进挑拣队列时理由可能尚未生成，空理由由
 * 挑拣件回退通用兜底句；id 是回执回源定位键，空白无法对账，构造期拒绝。
 *
 * @param id 候选唯一标识；非空白。
 * @param score 推荐分；挑拣降序依据，本件不做归一与区间钳制。
 * @param reasons 理由清单；空表表示该候选暂无可用理由。
 */
data class ExplainCandidate(
    val id: String,
    val score: Double,
    val reasons: List<ExplainReason>,
) {
    init {
        require(id.isNotBlank()) { "ExplainCandidate.id 禁空白: [$id]" }
    }

    /** 是否持有可用理由；空表由挑拣件回退通用兜底。 */
    fun hasReasons(): Boolean = reasons.isNotEmpty()
}
