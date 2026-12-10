package io.legado.app.core.host.layercount

/**
 * 双权重排序主机：组内归一化后按方案加权打分，输出 TopK 与逐条贡献分解。
 *
 * 归一化口径：各段除以组内最大值；最大值 ≤ 0 时该段归一为 0，防止除零。
 * 为什么组内归一：耗漆量与道数量纲不同，先压到 [0,1] 再加权，避免量大的一段压垮另一段。
 * 稳定性：分数并列时按 id 升序兜底，同一清单重复排序结果一致（幂等）。
 */
object LayercountHost {

    /**
     * 排序主入口。
     *
     * @param items 器件清单；空清单返回空列表。
     * @param scheme 权重方案。
     * @param k 取前 K 名；负数回落 0，超过条目数回落全量。
     */
    fun rank(
        items: List<LayerCountItem>,
        scheme: LayerCountScheme,
        k: Int
    ): List<LayerCountScore> {
        if (items.isEmpty()) return emptyList()

        val context = buildContext(items)

        val scored = items.map { item ->
            val normVolume = if (context.hasVolumeScale) safeVolume(item.volumeMl) / context.maxVolume else 0.0
            val normPasses = if (context.hasPassScale) {
                item.passes.coerceAtLeast(0).toDouble() / context.maxPasses
            } else {
                0.0
            }

            val volumeSegment = scheme.wVolume * normVolume
            val passSegment = scheme.wPass * normPasses
            val score = volumeSegment + passSegment

            // 占比分解：分数为 0 时两段占比均回落 0.0，不做 0/0。
            val volumeShare = if (score > 0.0) volumeSegment / score else 0.0
            val passShare = if (score > 0.0) passSegment / score else 0.0

            LayerCountScore(
                rank = 0,
                item = item,
                score = round3(score),
                normVolume = round3(normVolume),
                normPasses = round3(normPasses),
                volumeSegment = round3(volumeSegment),
                passSegment = round3(passSegment),
                volumeShare = round3(volumeShare),
                passShare = round3(passShare),
                scheme = scheme
            )
        }

        // 分数降序、id 升序：并列结果确定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<LayerCountScore> { it.score }
                .thenBy { it.item.id }
        )

        val limit = when {
            k < 0 -> 0
            k > sorted.size -> sorted.size
            else -> k
        }

        return sorted.take(limit).mapIndexed { index, score ->
            score.copy(rank = index + 1)
        }
    }

    /** 只取第一名的便捷入口。 */
    fun topOne(items: List<LayerCountItem>, scheme: LayerCountScheme): LayerCountScore? =
        rank(items, scheme, 1).firstOrNull()

    /** 取前 K 名的 id 列表；空清单返回空列表。 */
    fun topIds(items: List<LayerCountItem>, scheme: LayerCountScheme, k: Int): List<String> =
        rank(items, scheme, k).map { it.item.id }

    /** 筛选分数不低于阈值的条目；阈值约定 [0,1]，越界或非有限按 0 兜底。 */
    fun filterByThreshold(
        items: List<LayerCountItem>,
        scheme: LayerCountScheme,
        threshold: Double
    ): List<LayerCountScore> {
        val floor = if (threshold.isFinite()) threshold.coerceIn(0.0, 1.0) else 0.0
        return rank(items, scheme, items.size).filter { it.score >= floor }
    }

    /** 全清单分数中位数；空清单回落 0.0。 */
    fun medianScore(items: List<LayerCountItem>, scheme: LayerCountScheme): Double {
        val scores = rank(items, scheme, items.size).map { it.score }
        if (scores.isEmpty()) return 0.0
        val sorted = scores.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 两套方案分别排序：一次调用拿到两套名次，用于方案对照。 */
    fun rankAllSchemes(items: List<LayerCountItem>): Map<LayerCountScheme, List<LayerCountScore>> =
        LayerCountScheme.values().associateWith { scheme -> rank(items, scheme, items.size) }

    /** 按 id 取单条分数；查无此件返回 null，调用方自行判空。 */
    fun scoreById(
        items: List<LayerCountItem>,
        scheme: LayerCountScheme,
        id: String
    ): LayerCountScore? =
        rank(items, scheme, items.size).firstOrNull { it.item.id == id }

    /** 以中位数为界拆分：上半段与下半段，名次顺序各自保留。 */
    fun splitByMedian(
        items: List<LayerCountItem>,
        scheme: LayerCountScheme
    ): Pair<List<LayerCountScore>, List<LayerCountScore>> {
        val ranked = rank(items, scheme, items.size)
        val median = medianScore(items, scheme)
        val above = ranked.filter { it.score >= median }
        val below = ranked.filter { it.score < median }
        return above to below
    }

    /** 两段加权值的组内平均：回看材料段与工时段各占多少分量。 */
    fun averageSegments(
        items: List<LayerCountItem>,
        scheme: LayerCountScheme
    ): Pair<Double, Double> {
        val ranked = rank(items, scheme, items.size)
        if (ranked.isEmpty()) return 0.0 to 0.0
        val avgVolume = ranked.sumOf { it.volumeSegment } / ranked.size
        val avgPass = ranked.sumOf { it.passSegment } / ranked.size
        return round3(avgVolume) to round3(avgPass)
    }

    /** 方案权重文字注记：材料段与工时段各占几成，供清单卡片展示。 */
    fun weightDescription(scheme: LayerCountScheme): String =
        "${scheme.label}：耗漆 ${formatRatio(scheme.wVolume)}，道数 ${formatRatio(scheme.wPass)}"

    /** 方案权重合计；约定为 1.0，留作校验入口。 */
    fun weightSum(scheme: LayerCountScheme): Double =
        round3(scheme.wVolume + scheme.wPass)

    /** 单件归一化分量：按组内最大值压到 [0,1]，无尺度时回落 0.0。 */
    fun normalizeItem(
        item: LayerCountItem,
        context: LayerCountContext
    ): Pair<Double, Double> {
        val normVolume = if (context.hasVolumeScale) safeVolume(item.volumeMl) / context.maxVolume else 0.0
        val normPasses = if (context.hasPassScale) {
            item.passes.coerceAtLeast(0).toDouble() / context.maxPasses
        } else {
            0.0
        }
        return round3(normVolume) to round3(normPasses)
    }

    /** 构造归一化上下文：非法值先兜底为 0，保证最大值有限。 */
    fun buildContext(items: List<LayerCountItem>): LayerCountContext {
        val maxVolume = items.maxOfOrNull { safeVolume(it.volumeMl) } ?: 0.0
        val maxPasses = items.maxOfOrNull { it.passes.coerceAtLeast(0) } ?: 0
        return LayerCountContext(maxVolume = maxVolume, maxPasses = maxPasses)
    }

    /** 耗漆量兜底：NaN / 无穷 / 负值按 0 计，保证加权值有限。 */
    private fun safeVolume(value: Double): Double =
        when {
            value.isNaN() || value.isInfinite() -> 0.0
            value < 0.0 -> 0.0
            else -> value
        }

    /** 三位小数收口：排序与占比到千分位足够，多余位数是伪精度。 */
    private fun round3(value: Double): Double =
        Math.round(value * 1000.0) / 1000.0

    /** 权重转成成数文字：0.5 → 五成，便于工艺注记阅读。 */
    private fun formatRatio(value: Double): String =
        String.format("%.0f 成", value * 10.0)
}
