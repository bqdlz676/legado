package io.legado.app.core.host.fjordweight

// 双权重排序宿主：按面积与人口承载力在批次内归一化后打分排序，输出 TopK 与贡献分解。
// 适用条件：同一批次内的区域量纲一致；跨年代、跨量级的区域先归一化再进本宿主。
class FjordWeightHost {

    // 主入口。mix 仅在混合方案下使用，默认对半。
    // 先判空批与 TopK 合法性，再逐区挡下负/NaN/无穷，避免脏值进入份额分母拖偏归一化。
    fun rank(
        regions: List<FjordRegion>,
        scheme: FjordWeightScheme,
        topK: Int,
        mix: FjordMixWeights = FjordMixWeights.HALF_HALF
    ): FjordWeightResultSealed {
        if (regions.isEmpty()) {
            return FjordWeightResultSealed.Failure(FjordWeightError.E_EMPTY, "参评区域为空")
        }
        if (topK < 1) {
            return FjordWeightResultSealed.Failure(FjordWeightError.E_BAD_K, "TopK 必须大于等于 1")
        }

        // 逐区校验：面积与承载力都不允许负数、NaN、无穷；脏值在这一层挡下。
        for (region in regions) {
            if (region.area.isNaN() || region.area.isInfinite() || region.area < 0.0) {
                return FjordWeightResultSealed.Failure(
                    FjordWeightError.E_BAD_AREA,
                    "区域 ${region.id} 面积非法：${region.area}"
                )
            }
            if (region.capacity.isNaN() || region.capacity.isInfinite() || region.capacity < 0.0) {
                return FjordWeightResultSealed.Failure(
                    FjordWeightError.E_BAD_CAPACITY,
                    "区域 ${region.id} 承载力非法：${region.capacity}"
                )
            }
        }

        val totalArea = regions.sumOf { it.area }
        val totalCapacity = regions.sumOf { it.capacity }

        val scored = regions.map { region ->
            val areaShare = shareOf(region.area, totalArea)
            val capShare = shareOf(region.capacity, totalCapacity)
            val (score, areaPart, capPart) = scoreOf(scheme, mix, areaShare, capShare)
            FjordRanked(
                id = region.id,
                areaShare = areaShare,
                capacityShare = capShare,
                blendedScore = score,
                areaContribution = areaPart,
                capacityContribution = capPart,
                rank = 0
            )
        }

        // 排序：分数降序；同分按 id 升序，保证并列时结果确定、可复现。
        val ordered = scored.sortedWith(
            compareByDescending<FjordRanked> { it.blendedScore }.thenBy { it.id }
        )
        val ranked = ordered.mapIndexed { index, item -> item.copy(rank = index + 1) }
        val k = if (topK > ranked.size) ranked.size else topK
        val top = ranked.take(k)

        val result = FjordWeightResult(
            scheme = scheme,
            totalArea = totalArea,
            totalCapacity = totalCapacity,
            ranked = ranked,
            topK = top
        )
        return FjordWeightResultSealed.Success(result)
    }

    // 份额：分母为零时该项份额记 0，避免除零；全零区域在该权重下不占分。
    private fun shareOf(value: Double, total: Double): Double {
        if (total <= 0.0) return 0.0
        return value / total
    }

    // 按方案出分与贡献分解。三套方案切换只在这一处，分解字段始终齐全，方便对照解释。
    private fun scoreOf(
        scheme: FjordWeightScheme,
        mix: FjordMixWeights,
        areaShare: Double,
        capShare: Double
    ): Triple<Double, Double, Double> {
        return when (scheme) {
            FjordWeightScheme.AREA_ONLY -> Triple(areaShare, areaShare, 0.0)
            FjordWeightScheme.CAPACITY_ONLY -> Triple(capShare, 0.0, capShare)
            FjordWeightScheme.BLENDED -> {
                val areaPart = mix.areaWeight * areaShare
                val capPart = mix.capacityWeight * capShare
                Triple(areaPart + capPart, areaPart, capPart)
            }
        }
    }

    // 单区合法性预检：供录入层即时反馈，不进入排序链路。
    fun isRegionValid(region: FjordRegion): Boolean {
        val areaOk = !region.area.isNaN() && !region.area.isInfinite() && region.area >= 0.0
        val capOk = !region.capacity.isNaN() && !region.capacity.isInfinite() && region.capacity >= 0.0
        return areaOk && capOk && region.id.isNotBlank()
    }

    // 方案文案：图例与设置页直接引用，code 与 label 不拆开硬编码。
    fun schemeLabel(scheme: FjordWeightScheme): String {
        return "${scheme.code}·${scheme.label}"
    }

    // 取 TopK 的 id 序列；只回标识，注记层按 id 回查原始区域。
    fun topIds(result: FjordWeightResult): List<String> {
        return result.topK.map { it.id }
    }

    // 分数最高与最低之差：衡量批次内权重悬殊程度；无样本返回 0。
    fun scoreSpread(result: FjordWeightResult): Double {
        if (result.ranked.isEmpty()) return 0.0
        val scores = result.ranked.map { it.blendedScore }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    // 混合配比是否归一：两套权重和应等于 1；不归一时调用方先调整配比再排序。
    fun mixIsNormalized(mix: FjordMixWeights): Boolean {
        val sum = mix.areaWeight + mix.capacityWeight
        return mix.areaWeight >= 0.0 && mix.capacityWeight >= 0.0 && kotlin.math.abs(sum - 1.0) <= 1e-9
    }
}
