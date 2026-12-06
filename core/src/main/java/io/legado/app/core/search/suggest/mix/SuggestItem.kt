package io.legado.app.core.search.suggest.mix

/**
 * 建议项来源封闭枚举：历史 / 前缀 / 热词。
 *
 * 为什么封闭枚举：合并层留痕与兜底分流都要认来源；新增来源必须补进本枚举，并在
 * [SuggestMix] 去重口径与 [SuggestTrace] 贡献计数里同步登记。
 */
enum class SuggestSource {
    /** 来自搜索历史。 */
    HISTORY,

    /** 来自前缀补全。 */
    PREFIX,

    /** 来自热词兜底 / 热词表。 */
    HOT,
}

/**
 * 一条合并候选建议项：来源 + 文本 + 排序分。
 *
 * 为什么分数只用于排序：上屏展示不直接渲染分数；多源合并时同文本取分高者，分数高低只决定
 * 胜出与先后，不映射成展示星级。本件纯数据，不持有时钟、不联网。
 *
 * @param source 来源类别，见 [SuggestSource]
 * @param text 上屏词面；同文本去重按精确相等比较
 * @param score 排序分；越大越靠前
 */
data class SuggestItem(
    val source: SuggestSource,
    val text: String,
    val score: Int,
)
