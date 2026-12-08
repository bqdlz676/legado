package io.legado.app.core.host.dicrank

/**
 * 候选排序模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：按词性、词频、是否本义三档加权求和；输出带分数的前 N 条。
 * 本包只做打分与排位，不读词典文件、不联网。
 */

/** 词性档位：决定基础权重；[Other] 为兜底词性。 */
enum class PosTag {
    Noun,
    Verb,
    Adjective,
    Other,
}

/**
 * 一条待排位候选。
 *
 * @property word 词条词面。
 * @property pos 词性档位。
 * @property frequency 词频；打分与同分兜底均使用。
 * @property isLiteral 是否本义；本义加固定奖励分。
 */
data class RankItem(
    val word: String,
    val pos: PosTag,
    val frequency: Int,
    val isLiteral: Boolean,
)

/**
 * 一条排位结果。
 *
 * @property word 词条词面。
 * @property score 加权总分；越高越靠前。
 * @property frequency 原词频，原样回带。
 */
data class RankedItem(
    val word: String,
    val score: Int,
    val frequency: Int,
)

/**
 * 排位事件回执集合。
 * 为什么动作与回执分开承载：Submit 描述入参与上限、Outcome 只带回结果表，链路两端各取所需不混读。
 */
sealed interface RankEvent {

    /** 一次排位提交：候选 [items] 与返回条数上限 [limit]。 */
    data class Submit(
        val items: List<RankItem>,
        val limit: Int,
    ) : RankEvent

    /** 排位回执：结果只读表。 */
    data class Outcome(
        val ranked: List<RankedItem>,
    ) : RankEvent
}
