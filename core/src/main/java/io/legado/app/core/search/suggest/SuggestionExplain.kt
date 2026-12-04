package io.legado.app.core.search.suggest

/**
 * 被同 `(kind, id)` 去重压制的一条候选：来源域、原始分、展示词，供 explain 留痕。
 *
 * @param source 被压制候选的来源域名
 * @param score 被压制候选的原始分（未被改写）
 * @param label 被压制候选的展示词
 */
data class SuppressedEntry(
    val source: String,
    val score: Int,
    val label: String,
)

/**
 * 一条保留结果的溯源轨迹：胜出来源、原始分、被压制清单。
 *
 * @param source 胜出候选的来源域名
 * @param score 胜出候选的原始分
 * @param suppressed 去重时被压制的同键候选；无压制为空表
 */
data class SuggestionTrace(
    val source: String,
    val score: Int,
    val suppressed: List<SuppressedEntry>,
)

/**
 * 结果一句话来源说明：把溯源轨迹拼成可直接展示的短句。
 *
 * 为什么单独成件：文案口径集中一处，排序 / 去重规则改动时说明文案不漏改；与
 * `core/data/budget/BudgetVerdict` 同口径——策略与人话一一对应，不散进编排件里。
 */
object SuggestionExplain {

    /**
     * 拼一句来源说明。
     *
     * 无压制：`来自「人物库」，原始分 900。`
     * 有压制：`来自「人物库」，原始分 900；去重时压制「词库」760 分「周公」、「典故库」700 分「周公」。`
     */
    fun explain(trace: SuggestionTrace): String {
        val head = "来自「${trace.source}」，原始分 ${trace.score}"
        if (trace.suppressed.isEmpty()) return "$head。"
        val body = trace.suppressed.joinToString("、") {
            "「${it.source}」${it.score} 分「${it.label}」"
        }
        return "$head；去重时压制 $body。"
    }
}
