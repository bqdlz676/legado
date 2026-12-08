package io.legado.app.core.host.dicfuzzy

/**
 * 模糊匹配模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：以编辑距离（Levenshtein）为第一排序键；距离相同按字长升序、频次降序；
 * 距离超阈的候选不入选。本包只做算法排序，不读词典文件、不联网。
 */

/**
 * 词典池中的一条待匹配词条。
 *
 * @property word 词条词面。
 * @property frequency 词频；同分排位时越大越靠前。
 */
data class FuzzyEntry(
    val word: String,
    val frequency: Int,
)

/**
 * 一条入选的模糊匹配结果。
 *
 * @property word 词条词面。
 * @property distance 与查询词的编辑距离；0 表示全等。
 * @property frequency 词条词频，原样回带。
 */
data class FuzzyMatch(
    val word: String,
    val distance: Int,
    val frequency: Int,
)

/**
 * 模糊匹配事件回执集合。
 * 为什么动作与回执分开承载：Query 描述入参、Answer 只带回入选结果，链路两端各取所需不混读。
 */
sealed interface FuzzyEvent {

    /** 一次查询：查询词 [query] 与待匹配池 [pool]。 */
    data class Query(
        val query: String,
        val pool: List<FuzzyEntry>,
    ) : FuzzyEvent

    /** 匹配回执：入选结果只读表。 */
    data class Answer(
        val matches: List<FuzzyMatch>,
    ) : FuzzyEvent
}
