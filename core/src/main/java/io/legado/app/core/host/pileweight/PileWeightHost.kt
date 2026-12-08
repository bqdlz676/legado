package io.legado.app.core.host.pileweight

import io.legado.app.core.host.pileweight.PileWeightCode.ERR_EMPTY
import io.legado.app.core.host.pileweight.PileWeightCode.ERR_INVALID_K
import io.legado.app.core.host.pileweight.PileWeightCode.ERR_NAN
import io.legado.app.core.host.pileweight.PileWeightCode.ERR_OK
import io.legado.app.core.host.pileweight.PileWeightScheme.BALANCED
import io.legado.app.core.host.pileweight.PileWeightScheme.DENSITY_FIRST

/**
 * Host：双权重打分与排序。
 * 流程：校验 → 两段分别 min-max 归一 → 按方案加权求和 → 降序排 → 截断 TopK。
 * 归一化分母为零（全样本同值）时取中性 0.5，不做除法，天然规避除零。
 */
class PileWeightHost {

    /**
     * 入口：对一批毯样排序。
     * 校验失败返回 ok=false 的确定空结果，不抛异常；TopK 超过样本数时取全量。
     */
    fun rank(samples: List<PileWeightSample>, config: PileWeightConfig): PileWeightResult {
        if (samples.isEmpty()) {
            return emptyResult(ERR_EMPTY)
        }
        if (config.topK < 0) {
            return emptyResult(ERR_INVALID_K)
        }
        if (samples.any { !it.yield.isFinite() || !it.density.isFinite() }) {
            return emptyResult(ERR_NAN)
        }

        val scheme = config.scheme
        val normYields = normalize(samples.map { it.yield })
        val normDensities = normalize(samples.map { it.density })

        val ranked = samples.mapIndexed { index, sample ->
            val normY = normYields[index]
            val normD = normDensities[index]
            val yieldPart = scheme.yieldWeight * normY
            val densityPart = scheme.densityWeight * normD
            val score = yieldPart + densityPart
            // 贡献分解：两段加权值占总分的比例；总分为 0 时各给 0.5 中性占比，避免除零。
            val yieldShare = if (score > 0.0) yieldPart / score else 0.5
            val densityShare = 1.0 - yieldShare
            PileWeightRank(
                id = sample.id,
                score = score,
                normYield = normY,
                normDensity = normD,
                yieldPart = yieldPart,
                densityPart = densityPart,
                yieldShare = yieldShare,
                densityShare = densityShare,
                rank = 0
            )
        }

        // 排序：得分降序；同分按样号升序，保证平票时结果确定可复现。
        val sorted = ranked.sortedWith(
            compareByDescending<PileWeightRank> { it.score }.thenBy { it.id }
        )
        val withRank = sorted.mapIndexed { index, rankItem ->
            rankItem.copy(rank = index + 1)
        }

        val k = config.topK.coerceAtMost(withRank.size)
        val topK = if (k <= 0) emptyList() else withRank.take(k)

        return PileWeightResult(
            ok = true,
            allRanked = withRank,
            topK = topK,
            errorCode = ERR_OK
        )
    }

    /**
     * 两套方案名次扰动：分别排序后逐条比较名次，统计名次发生变化的样本数。
     * 扰动越大说明权重取向越能改变榜单；任一方案失效时返回 0，不抛异常。
     */
    fun schemeRankFlipCount(samples: List<PileWeightSample>): Int {
        if (samples.isEmpty()) return 0
        val balanced = rank(samples, PileWeightConfig(BALANCED, samples.size))
        val densityFirst = rank(samples, PileWeightConfig(DENSITY_FIRST, samples.size))
        if (!balanced.ok || !densityFirst.ok) return 0

        val balancedRank = balanced.allRanked.associate { it.id to it.rank }
        var flip = 0
        for (item in densityFirst.allRanked) {
            val before = balancedRank[item.id] ?: 0
            if (before != item.rank) flip++
        }
        return flip
    }

    /**
     * 得分极差：最高得分减最低得分；结果失效或为空时返回 0。
     * 极差越小说明样本在当前权重下越难拉开差距。
     */
    fun scoreSpread(result: PileWeightResult): Double {
        if (!result.ok || result.allRanked.isEmpty()) return 0.0
        val scores = result.allRanked.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /**
     * 取指定名次（从 1 起）的样号；名次越界或结果失效返回 null。
     * 返回 null 是本包唯一允许的空引用场景，调用方需判空。
     */
    fun idAtRank(result: PileWeightResult, rank: Int): String? {
        if (!result.ok) return null
        return result.allRanked.firstOrNull { it.rank == rank }?.id
    }

    /**
     * 占比均衡度：逐条两段占比差的绝对值取均值，越小说明两段贡献越接近。
     * 结果失效或为空时返回 0。
     */
    fun shareBalance(result: PileWeightResult): Double {
        if (!result.ok || result.allRanked.isEmpty()) return 0.0
        return result.allRanked.map { kotlin.math.abs(it.yieldShare - it.densityShare) }.average()
    }

    /** 全量名次样号列表：按当前名次顺序返回，供榜单渲染直接取用。 */
    fun rankIds(result: PileWeightResult): List<String> {
        if (!result.ok) return emptyList()
        return result.allRanked.map { it.id }
    }

    /** 平均得分：失效或空结果返回 0。 */
    fun meanScore(result: PileWeightResult): Double {
        if (!result.ok || result.allRanked.isEmpty()) return 0.0
        return result.allRanked.map { it.score }.average()
    }

    /** 参与排序的样本条数：失效结果返回 0。 */
    fun rankCount(result: PileWeightResult): Int {
        if (!result.ok) return 0
        return result.allRanked.size
    }

    /** 榜首得分：失效或空结果返回 0，供榜单头图取最高分。 */
    fun topScore(result: PileWeightResult): Double {
        if (!result.ok || result.allRanked.isEmpty()) return 0.0
        return result.allRanked.first().score
    }

    /**
     * 单调性校验：得分是否严格非增（同分允许并列）。
     * 用于回归防护排序被打乱；失效结果按非单调处理返回 false。
     */
    fun isDescending(result: PileWeightResult): Boolean {
        if (!result.ok) return false
        val scores = result.allRanked.map { it.score }
        return scores.zipWithNext().all { (a, b) -> a >= b }
    }

    /**
     * min-max 归一化到 0..1。
     * 分母为零（最大值等于最小值，全样本同值）时整列取中性 0.5：
     * 此时两段都没有区分度，取中性分既不抬高也不压低，排序由平票规则兜底。
     */
    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val span = max - min
        if (span <= 0.0) {
            return values.map { 0.5 }
        }
        return values.map { (it - min) / span }
    }

    /** 校验失败的确定空结果：列表为空对象而非 null，错误码带出口径。 */
    private fun emptyResult(code: Int): PileWeightResult {
        return PileWeightResult(
            ok = false,
            allRanked = emptyList(),
            topK = emptyList(),
            errorCode = code
        )
    }
}
