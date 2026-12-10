package io.legado.app.core.host.patinawearweight

// 双权重指标口径：批次内归一化、得分合成、贡献占比分解。
// 纯函数集合，不持有批次状态，同一组入参重复计算结果一致。

/** 权重指标计算器。 */
object WeightStats {

    /** 批次内 min-max 归一化：把面积或刻深压到 0–1 区间，便于两维同权相加。
     *  为什么用批次内极值而不是绝对量程：不同批次料差悬殊，绝对量程会让整批都挤在低分端；
     *  批次内归一保证每批都能拉开名次。
     *  并列保护：批次内最大值等于最小值时，所有条目归一为 1.0，
     *  避免除零，也避免同值料被压成 0 分。 */
    fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 1.0
        val raw = (value - min) / (max - min)
        return raw.coerceIn(0.0, 1.0)
    }

    /** 合成单维得分：归一值乘方案权重。
     *  权重在 WeightScheme 中声明，此处只做乘法，不另设权重表。 */
    fun dimensionScore(normalized: Double, weight: Double): Double = normalized * weight

    /** 贡献分解：面积得分、刻深得分与各自占总分比例。
     *  占比口径：某维得分除以总分；总分全 0 时两项占比记 0，
     *  不做 0/0；占比用于复盘高分件到底靠幅面还是靠深度。 */
    fun contribution(
        areaNorm: Double,
        depthNorm: Double,
        scheme: WeightScheme
    ): WeightContribution {
        val areaScore = dimensionScore(areaNorm, scheme.areaWeight)
        val depthScore = dimensionScore(depthNorm, scheme.depthWeight)
        val total = areaScore + depthScore
        val areaShare = if (total > 0.0) areaScore / total else 0.0
        val depthShare = if (total > 0.0) depthScore / total else 0.0
        return WeightContribution(
            areaScore = areaScore,
            depthScore = depthScore,
            areaShare = areaShare,
            depthShare = depthShare
        )
    }

    /** 总分：面积得分加刻深得分，排序只依据该值。 */
    fun totalScore(contribution: WeightContribution): Double =
        contribution.areaScore + contribution.depthScore

    /** K 值收敛：请求名次不超过批次条数，也不小于 1；
     *  为什么在 Stats 收敛：Host 只负责排序，截断规则集中在此便于复盘。 */
    fun clampK(k: Int, batchSize: Int): Int {
        if (batchSize <= 0) return 0
        if (k <= 0) return 1
        return minOf(k, batchSize)
    }

    /** 空贡献回落：坏批次条目使用，字段全 0，占比确定非空。 */
    fun zeroContribution(): WeightContribution = WeightContribution(
        areaScore = 0.0,
        depthScore = 0.0,
        areaShare = 0.0,
        depthShare = 0.0
    )

    /** 空条目回落：坏批次占位，编号为空串，名次 0。 */
    fun zeroRanked(): WeightRanked = WeightRanked(
        id = "",
        score = 0.0,
        rank = 0,
        contribution = zeroContribution()
    )

    /** 序列均值：空序列回落 0，避免批次汇总时除零。
     *  均值只作复盘展示，不参与归一化；归一化仍走批次内 min-max。 */
    fun average(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }

    /** 批次面积均值；空批次回落 0。 */
    fun averageArea(items: List<WeightItem>): Double =
        average(items.map { it.area })

    /** 批次刻深均值；空批次回落 0。 */
    fun averageDepth(items: List<WeightItem>): Double =
        average(items.map { it.depth })

    /** 得分极差：最高减最低，用于判断批次拉开名次的幅度。
     *  单条批次极差为 0，不除零。 */
    fun scoreSpread(ranked: List<WeightRanked>): Double {
        if (ranked.isEmpty()) return 0.0
        val scores = ranked.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 按方案标签反查方案；标签未命中回落均衡方案，不抛异常。
     *  标签来自方案枚举 label，外部传错时宁可走默认方案再由日志提示。 */
    fun schemeByLabel(label: String): WeightScheme =
        WeightScheme.values().firstOrNull { it.label == label } ?: WeightScheme.BALANCED

    /** 贡献分解展示串：面积与刻深各占几成，供复盘条目不重复算占比。 */
    fun shareText(contribution: WeightContribution): String =
        "面积 ${(contribution.areaShare * 100).toInt()}% / 刻深 ${(contribution.depthShare * 100).toInt()}%"

    /** 高于阈值的条目数；阈值为得分口径，不做归一化换算。 */
    fun countAbove(ranked: List<WeightRanked>, threshold: Double): Int =
        ranked.count { it.score >= threshold }

    /** 按编号查名次；查不到返回 -1，供上层定位单条刻件。 */
    fun rankOf(id: String, ranked: List<WeightRanked>): Int =
        ranked.firstOrNull { it.id == id }?.rank ?: -1

    /** 主导维度判断：面积占比高记面积，刻深占比高记刻深，持平记持平。
     *  占比差在 0.05 以内视为持平，避免噪声导致主导维度来回跳。 */
    fun dominantDimension(entry: WeightRanked): String {
        val diff = entry.contribution.areaShare - entry.contribution.depthShare
        return when {
            diff > 0.05 -> "面积"
            diff < -0.05 -> "刻深"
            else -> "持平"
        }
    }

    /** 方案权重对：面积权重与刻深权重一并返回，供权重展示与核对。 */
    fun weightPair(scheme: WeightScheme): Pair<Double, Double> =
        scheme.areaWeight to scheme.depthWeight

    /** 按名次取条目；名次越界回落零条目，不抛异常。 */
    fun atRank(ranked: List<WeightRanked>, rank: Int): WeightRanked =
        ranked.firstOrNull { it.rank == rank } ?: zeroRanked()

    /** 方案数量只读口径：当前两套，新增方案需同步枚举与权重表。 */
    fun schemeCount(): Int = WeightScheme.values().size

    /** 单条归一值对：面积与刻深分别归一后打包，供 Host 合成得分复用。
     *  极值由批次传入，本方法不自行取 min/max，保证同批次口径一致。 */
    fun normalizedPair(
        item: WeightItem,
        minArea: Double,
        maxArea: Double,
        minDepth: Double,
        maxDepth: Double
    ): Pair<Double, Double> =
        normalize(item.area, minArea, maxArea) to normalize(item.depth, minDepth, maxDepth)

    /** 两条得分是否并列：差值在 1e-9 以内视为同分，并列时再按编号升序排。 */
    fun isTie(left: WeightRanked, right: WeightRanked): Boolean =
        kotlin.math.abs(left.score - right.score) <= 1e-9
}
