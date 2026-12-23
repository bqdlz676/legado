package io.legado.app.core.recommenddeepen.similar

import kotlin.math.sqrt

/**
 * 标签权重向量件：归一化、点积、模长、加权余弦。纯函数，不持状态。
 *
 * 为什么先归一再算余弦：原始权重量纲不一（有的标签计数、有的评分），不归一会被
 * 大数值标签主导；归一后各标签权重落在同一尺度，余弦只反映方向重合度。
 * 全 0 权重 / 空表归一结果为空表，余弦按 0.0 收口，分母为模长乘积，模长为 0
 * 时直接返 0.0，不做除零。
 */
object SimilarVector {

    /**
     * 权重归一：丢弃权重 ≤0 的键，剩余权重按总和折成占比。
     *
     * @param raw 原始标签权重表
     * @return 权重占比表；总和 ≤0（全 0 / 全负 / 空表）时返空表，表示无可用标签。
     */
    fun normalize(raw: Map<String, Double>): Map<String, Double> {
        val positive = raw.filter { it.value > 0.0 }
        val sum = positive.values.sum()
        if (sum <= 0.0) {
            // 全 0 / 全负：无可用方向，返空表交由匹配件降级，不抛异常。
            return emptyMap()
        }
        return positive.mapValues { it.value / sum }
    }

    /** 点积：共享标签权重乘积之和；无共享键返 0.0。 */
    fun dot(a: Map<String, Double>, b: Map<String, Double>): Double {
        return a.entries.sumOf { (key, wa) -> b[key]?.let { wb -> wa * wb } ?: 0.0 }
    }

    /** 欧氏模长；空表 / 全 0 模长为 0.0，供余弦除零判定使用。 */
    fun norm(v: Map<String, Double>): Double = sqrt(v.values.sumOf { it * it })

    /**
     * 加权余弦相似度，结果钳制在 [0,1]。
     *
     * 任一侧归一后为空表（全 0 权重）→ 模长为 0，返 0.0，不除零；
     * 数值误差可能使余弦略超 1，统一钳制回区间内。
     */
    fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
        val na = norm(a)
        val nb = norm(b)
        if (na <= 0.0 || nb <= 0.0) {
            // 全 0 权重向量无方向：给 0 相似，而不是 NaN；降级口径由匹配件收口。
            return 0.0
        }
        val raw = dot(a, b) / (na * nb)
        return raw.coerceIn(0.0, 1.0)
    }

    /** 共享标签键数量；供回执记录重合面，不参与打分。 */
    fun sharedKeyCount(a: Map<String, Double>, b: Map<String, Double>): Int =
        (a.keys intersect b.keys).size
}
