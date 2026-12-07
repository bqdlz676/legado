package io.legado.app.core.host.gristflowweight

/**
 * 排序统计件：承载榜单规模、头名、次名分差与均值；不手写 copy/equals/hashCode。
 * 单列统计件是为了让宿主状态流转时，汇总数值保持扁平可对照。
 */
data class WeightStats(
    val millCount: Int,
    val itemCount: Int,
    val topId: String,
    val topScore: Double,
    val runnerUpScore: Double,
    val scoreGap: Double,
    val schemeLabel: String,
    val avgFlourKg: Double,
    val avgWaterM3: Double
) {

    /** 快照出口：返回自身副本，外部改不到内部字段。 */
    fun snapshot(): WeightStats = this.copy()

    /** 单位磨面耗水：平均耗水 / 平均磨面；磨面为 0 记 0，防除零。 */
    fun waterIntensity(): Double {
        return if (avgFlourKg > 0.0) avgWaterM3 / avgFlourKg else 0.0
    }

    /** 头名是否领跑：分差大于 0 即拉开；并列记 false，不夸大片差。 */
    fun leadsClearly(): Boolean = scoreGap > 0.0

    /** 是否均衡方案：按方案标签判断，供注记层区分两套口径。 */
    fun isBalanced(): Boolean = schemeLabel == Scheme.Balanced.label

    /** 空榜判定：条目数为 0 即空；与 Empty 基线对齐，避免外部再判 null。 */
    fun isEmpty(): Boolean = itemCount == 0

    /** 头名名次：有榜恒为 1，空榜记 0；保留方法供注记层取名次。 */
    fun topRank(): Int = if (itemCount > 0) 1 else 0

    /** 是否产量优先方案：按标签判断，与均衡口径对照。 */
    fun isOutputFirst(): Boolean = schemeLabel == Scheme.OutputFirst.label

    /** 头名注记：有榜记“榜首”，空榜回空串，不造占位名次。 */
    fun topRankLabel(): String = if (itemCount > 0) "榜首" else ""

    companion object {
        /** 空态基线：计数 0、头名空串、数值全 0；兜底路径都拿它，不造 null。 */
        val Empty = WeightStats(0, 0, "", 0.0, 0.0, 0.0, "", 0.0, 0.0)

        /** 由榜单起一份统计：头名取榜首，次名取第二，均值按条目平均；空榜回 Empty。 */
        fun fromRanked(items: List<RankedItem>, scheme: Scheme): WeightStats {
            if (items.isEmpty()) return Empty
            val top = items.first()
            val runnerUp = if (items.size >= 2) items[1].score else 0.0
            val flourSum = items.sumOf { it.flourKg }
            val waterSum = items.sumOf { it.waterM3 }
            return WeightStats(
                millCount = items.size,
                itemCount = items.size,
                topId = top.id,
                topScore = top.score,
                runnerUpScore = runnerUp,
                scoreGap = top.score - runnerUp,
                schemeLabel = scheme.label,
                avgFlourKg = flourSum / items.size,
                avgWaterM3 = waterSum / items.size
            )
        }

        /** 合并两份统计：计数相加，均值按条目数加权，头名取分数较高者。 */
        fun merge(a: WeightStats, b: WeightStats): WeightStats {
            val total = a.itemCount + b.itemCount
            if (total == 0) return Empty
            val weightedFlour = a.avgFlourKg * a.itemCount + b.avgFlourKg * b.itemCount
            val weightedWater = a.avgWaterM3 * a.itemCount + b.avgWaterM3 * b.itemCount
            val top = if (b.topScore > a.topScore) b else a
            return WeightStats(
                millCount = total,
                itemCount = total,
                topId = top.topId,
                topScore = top.topScore,
                runnerUpScore = top.runnerUpScore,
                scoreGap = top.scoreGap,
                schemeLabel = top.schemeLabel,
                avgFlourKg = weightedFlour / total,
                avgWaterM3 = weightedWater / total
            )
        }
    }
}
