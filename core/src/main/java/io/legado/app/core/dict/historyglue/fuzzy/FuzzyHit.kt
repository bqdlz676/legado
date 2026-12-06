package io.legado.app.core.dict.historyglue.fuzzy

/**
 * 召回的一条近词命中：词面 + 编辑距离 + 词频。
 *
 * 〔排序口径〕同距离内按词频降序，词频相同再按词面字典序升序；本对象字段即排序依据，
 * 排序动作在 [FuzzyMatcher] 内确定性完成。
 */
data class FuzzyHit(
    val word: String,
    val distance: Int,
    val frequency: Int,
)

/**
 * 近词召回留痕汇总：越界未召回候选数、空白候选数逐条可回源统计。
 *
 * 〔DUP 说明〕简单名 `Trace` 与 merge / evict 包同名，靠 FQN 隔离，包间互不 import；
 * 详见批单 DUP 节。
 */
data class Trace(
    /** 距离超出门槛、未进入命中表的候选条数。 */
    val outOfThreshold: Int,

    /** 折叠后为空白、未参与距离计算的候选条数。 */
    val blankCandidates: Int,
)

/**
 * 近词召回结论（sealed 两态；空查询 / 空词表也走合法回执，不抛异常、不返裸 null）。
 */
sealed interface FuzzyOutcome {

    /**
     * 召回成功态：有序命中表 + 生效门槛 + 门槛钳制标记 + 留痕。
     *
     * @param hits 距离升序 → 词频降序 → 字典序升序的近词序列
     * @param threshold 生效门槛（越界已钳制后的取值）
     * @param clamped `true` 表示入参门槛越界被钳制过；`false` 为原值合法
     * @param trace 越界 / 空白两类留痕
     */
    data class Hits(
        val hits: List<FuzzyHit>,
        val threshold: Int,
        val clamped: Boolean,
        val trace: Trace,
    ) : FuzzyOutcome

    /**
     * 空表态：查询词面折叠后为空白，或候选词表为空。照样带回生效门槛、钳制标记与留痕，
     * 交上层展示「无近词」，不静默降级成裸空列表。
     */
    data class NoMatch(
        val reason: String,
        val threshold: Int,
        val clamped: Boolean,
        val trace: Trace,
    ) : FuzzyOutcome
}
