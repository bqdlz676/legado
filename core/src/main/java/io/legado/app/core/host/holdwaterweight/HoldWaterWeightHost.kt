package io.legado.app.core.host.holdwaterweight

/**
 * 双权重排序器：按盛水比与耗木双权重给桶次排序，输出 TopK 与逐条贡献分解。
 * 设计约束：空清单返回空结果不抛异常；归一化分母为零时回退中性得分；
 * 非有限数值在入场处按最差段处理，不让 NaN 渗进总分。
 */
class HoldWaterWeightHost {

    /**
     * 排序主入口。
     * 计算顺序：空清单先落码 → 两段得分分别归一化 → 加权求和 → 贡献占比分解 →
     * 按总分降序、桶名升序 tie-break → 打排名。
     * 为什么先归一化再加权：盛水比与耗木原始量纲不同，不归一化则耗木数值会靠量级压过盛水段。
     */
    fun rank(items: List<BucketScoreItem>, scheme: WeightScheme, topK: Int): WeightResult {
        if (items.isEmpty()) {
            return WeightResult(
                ranked = emptyList(),
                scheme = scheme,
                topK = topK,
                errorCode = WeightCode.ERR_EMPTY_LIST,
                message = "待排清单为空，返回空结果",
            )
        }

        val minWood = minWoodUse(items)
        val maxWood = maxWoodUse(items)
        val woodRange = maxWood - minWood

        val scored = items.map { item ->
            val waterScore = normalizeWater(item.capacityRatio)
            val woodScore = normalizeWood(item.woodUse, minWood, maxWood, woodRange)
            val waterPart = scheme.waterWeight * waterScore
            val woodPart = scheme.woodWeight * woodScore
            val totalPart = waterPart + woodPart
            val score = totalPart
            val waterShare = safeDivide(waterPart, totalPart)
            val woodShare = safeDivide(woodPart, totalPart)
            ScoredBucket(
                name = item.name,
                score = score,
                waterScore = waterScore,
                woodScore = woodScore,
                waterPartShare = waterShare,
                woodPartShare = woodShare,
                rank = 0,
            )
        }

        // 排序：总分高者在前；总分相同按桶名字典序升序，保证并列结果确定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<ScoredBucket> { it.score }.thenBy { it.name }
        )
        val ranked = sorted.mapIndexed { index, bucket ->
            bucket.copy(rank = index + 1)
        }

        val safeK = if (topK < 0) 0 else topK
        return WeightResult(
            ranked = ranked,
            scheme = scheme,
            topK = safeK,
            errorCode = WeightCode.OK,
            message = "按${scheme.label}方案排出 ${ranked.size} 桶",
        )
    }

    /** 取 TopK 切片；K 大于清单长度时返回全量，K 非正返回空表，均不抛异常。 */
    fun topOf(result: WeightResult, k: Int): List<ScoredBucket> {
        if (k <= 0 || result.ranked.isEmpty()) {
            return emptyList()
        }
        return result.ranked.take(k)
    }

    /** 盛水段归一化：合法值截到 0..1，非有限值按 0 分处理。 */
    private fun normalizeWater(capacityRatio: Double): Double {
        if (capacityRatio.isNaN() || capacityRatio.isInfinite()) {
            return 0.0
        }
        return when {
            capacityRatio < 0.0 -> 0.0
            capacityRatio > 1.0 -> 1.0
            else -> capacityRatio
        }
    }

    /**
     * 省木段归一化：woodUse 越小得分越高，故取 1 减线性归一化值。
     * 为什么全相等时给 0.5：耗木无差异时既不奖也不罚，中性分避免并列被随机拉开。
     */
    private fun normalizeWood(
        woodUse: Double,
        minWood: Double,
        maxWood: Double,
        woodRange: Double,
    ): Double {
        if (woodUse.isNaN() || woodUse.isInfinite()) {
            return 0.0
        }
        if (woodRange <= 0.0) {
            return 0.5
        }
        val norm = (woodUse - minWood) / woodRange
        val clamped = when {
            norm < 0.0 -> 0.0
            norm > 1.0 -> 1.0
            else -> norm
        }
        return 1.0 - clamped
    }

    private fun minWoodUse(items: List<BucketScoreItem>): Double {
        var min = Double.POSITIVE_INFINITY
        for (item in items) {
            if (!item.woodUse.isNaN() && !item.woodUse.isInfinite() && item.woodUse < min) {
                min = item.woodUse
            }
        }
        return if (min.isInfinite()) 0.0 else min
    }

    private fun maxWoodUse(items: List<BucketScoreItem>): Double {
        var max = Double.NEGATIVE_INFINITY
        for (item in items) {
            if (!item.woodUse.isNaN() && !item.woodUse.isInfinite() && item.woodUse > max) {
                max = item.woodUse
            }
        }
        return if (max.isInfinite()) 0.0 else max
    }

    /** 安全除法：分母非正回退 0.0，贡献占比环节禁止除零。 */
    private fun safeDivide(numerator: Double, denominator: Double): Double {
        if (denominator.isNaN() || denominator.isInfinite() || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }
}
