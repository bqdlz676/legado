package io.legado.app.core.search.orchestra.rank

import io.legado.app.core.search.orchestra.merge.HitItem

/**
 * 归一后的命中载体：原始得分、归一值、来源权重、加权值一并留存，供排查与加成 / 解释层取用。
 *
 * @param item 原始命中条目
 * @param normalized 同来源内 min-max 归一到 [0,1] 的值（未乘权重）；来源内分数全相同取中性 0.5
 * @param weight 命中来源权重；未配置取 1.0，负值钳为 0
 * @param weighted 归一值 × 权重，钳在 [0,1]；排序主用此值
 */
data class ScoredHit(
    val item: HitItem,
    val normalized: Float,
    val weight: Float,
    val weighted: Float,
)

/**
 * 多源得分归一（纯函数）：不同召回源量纲不一致，先在各源内部做 min-max 拉到 0..1，
 * 再乘可配来源权重。
 *
 * 〔归一口径〕按 [HitItem.source] 分组，组内 `(s - min) / (max - min)`；max == min 时
 * 该源所有条目取中性 0.5（不除零、不产生 NaN）。权重表缺省来源取 1.0；权重为 0 的来源
 * 加权后恒 0，可用于临时压掉某一路召回而不删条目。
 *
 * 〔边界〕空输入返回空表；纯函数同参同果；不读时钟 / IO / 随机，不改写入参。
 */
object ScoreNorm {

    /**
     * @param items 合并去重后的命中
     * @param weights 来源 → 权重；缺省 1.0
     */
    fun normalize(items: List<HitItem>, weights: Map<String, Float> = emptyMap()): List<ScoredHit> {
        val ranges = items.groupBy { it.source }.mapValues { (_, list) ->
            val scores = list.map { it.rawScore }
            (scores.minOrNull() ?: 0f) to (scores.maxOrNull() ?: 0f)
        }
        return items.map { item ->
            val (min, max) = ranges.getValue(item.source)
            val norm = if (max == min) 0.5f else (item.rawScore - min) / (max - min)
            val weight = (weights[item.source] ?: 1.0f).coerceAtLeast(0f)
            val weighted = (norm.coerceIn(0f, 1f) * weight).coerceIn(0f, 1f)
            ScoredHit(item, norm.coerceIn(0f, 1f), weight, weighted)
        }
    }
}
