package io.legado.app.core.people.dossier.disambig

/**
 * 消歧打分权重与门槛（集中一处；只写整数倍率，不写概率口径，单测逐例核对）。
 *
 * 排序口径：朝代是跨朝同名最强排他维度 → 事迹重合 → 独立来源数；
 * 同名字面全等只是入场券，不进本件加分（候选本就同组同名）。
 *
 * 〔DUP 隔离〕仓内 `core.recommend.score.RecommendationScorer` 已有嵌套名
 * `ScoreWeights`／`ScoredCandidate`；本件更名 `DisambigWeights`／`DisambigScored`，
 * 包 FQN 亦不同（`...people.dossier.disambig`），两层隔离，旧件不动。
 */
object DisambigWeights {

    /** 朝代一致：跨朝同名最常见，朝代命中区分度最高。 */
    const val W_DYNASTY: Int = 40

    /** 单条事迹重合加分；事迹分设上限，避免长事迹清单压过朝代维度。 */
    const val W_DEED_MATCH: Int = 15

    /** 事迹重合加分上限条数：超过此数的重合事迹不再累加。 */
    const val DEED_MATCH_CAP: Int = 3

    /** 单条独立来源加分；来源分同样设上限，防单一长来源清单刷分。 */
    const val W_SOURCE: Int = 8

    /** 来源加分上限条数。 */
    const val SOURCE_CAP: Int = 3

    /** 朝代明确冲突：互斥证据，负向压制，压过中性线索。 */
    const val M_DYNASTY_CONFLICT: Int = 30

    /** 决胜线：总分低于此值视为线索不足，落「存疑」出口，不在同名者间硬挑。 */
    const val RESOLVE_MIN_SCORE: Int = 35

    /** 平手容差：前两名分差不超过此值视为平手，落存疑交上层再判。 */
    const val TIE_MARGIN: Int = 5

    /** 交叉验证最少独立来源数：低于此数即使总分过线也降档存疑（孤证不立）。 */
    const val MIN_INDEPENDENT_SOURCES: Int = 2
}
