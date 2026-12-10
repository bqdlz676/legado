package io.legado.app.core.host.pitchpipeweight

/**
 * 乐悬排序候选条目：枚数与音域跨度两个原始维度。
 * 为什么只存原始维度：归一化与加权在 Host/Math 层统一做，
 * 条目本身保持不可变，两套权重可反复切换复算。
 */
data class PitchpipeWeightItem(
    val itemId: String,
    val bellCount: Int,
    val spanCents: Double
)

/**
 * 两套可切换权重：
 * COUNT_FIRST 枚数优先（枚数 0.7 / 跨度 0.3）；
 * SPAN_FIRST 音域优先（枚数 0.3 / 跨度 0.7）。
 * 权重写死在枚举内，切换时不改算法只换系数。
 */
enum class PitchpipeWeightScheme(val countWeight: Double, val spanWeight: Double, val label: String) {
    COUNT_FIRST(0.7, 0.3, "枚数优先"),
    SPAN_FIRST(0.3, 0.7, "音域优先");

    companion object {
        /** 按名反查；未知名回落到枚数优先，保证调用方总有确定方案。 */
        fun safeOf(name: String?): PitchpipeWeightScheme =
            values().firstOrNull { it.name == name } ?: COUNT_FIRST
    }
}

/**
 * 加权打分结果：含两套归一化值与贡献分解。
 * 贡献分解 = 权重 × 归一化值；两项贡献之和即总分，便于回源对账。
 */
data class PitchpipeWeightScore(
    val itemId: String,
    val bellCount: Int,
    val spanCents: Double,
    val normalizedCount: Double,
    val normalizedSpan: Double,
    val countContribution: Double,
    val spanContribution: Double,
    val totalScore: Double,
    val rank: Int
) {
    companion object {
        /** 空批次占位条目：全零，id 为空串，不出现可空值。 */
        val EMPTY: PitchpipeWeightScore = PitchpipeWeightScore(
            itemId = "",
            bellCount = 0,
            spanCents = 0.0,
            normalizedCount = 0.0,
            normalizedSpan = 0.0,
            countContribution = 0.0,
            spanContribution = 0.0,
            totalScore = 0.0,
            rank = 0
        )
    }
}

/**
 * 归一化与加权纯函数计算器。
 * 归一化用批次内 min-max；批次内全部相等时退化到 0.5，
 * 避免除零后整批得 NaN——这是边界迂回口径，写死在此处。
 */
object PitchpipeWeightMath {

    /** 一维 min-max 归一化；最大最小相等时取 0.5。 */
    fun normalize(value: Double, min: Double, max: Double): Double {
        if (!value.isFinite()) {
            return 0.0
        }
        if (max <= min) {
            return 0.5
        }
        val raw = (value - min) / (max - min)
        return raw.coerceIn(0.0, 1.0)
    }

    /**
     * 单条加权：两项贡献分别算出再求和。
     * 适用条件：归一化值在 [0,1]，权重和为 1（枚数优先与音域优先均满足）。
     */
    fun weigh(
        normalizedCount: Double,
        normalizedSpan: Double,
        scheme: PitchpipeWeightScheme
    ): Pair<Double, Double> {
        val countPart = scheme.countWeight * normalizedCount
        val spanPart = scheme.spanWeight * normalizedSpan
        return countPart to spanPart
    }

    /** 总分 = 枚数贡献 + 跨度贡献；单独成函数便于对账时复算。 */
    fun totalOf(countPart: Double, spanPart: Double): Double = countPart + spanPart

    /** 权重和：两套方案的枚数与跨度权重之和均应为 1，复核用。 */
    fun weightSum(scheme: PitchpipeWeightScheme): Double =
        scheme.countWeight + scheme.spanWeight

    /** 退化批次判定：最大最小相等时归一化走 0.5 兜底，此处暴露同一口径。 */
    fun isDegenerate(min: Double, max: Double): Boolean = max <= min

    /** 枚数侧贡献占比：枚数贡献 / 两侧贡献和；两侧全零返回 0，不除零。 */
    fun countSideRatio(countPart: Double, spanPart: Double): Double {
        val total = countPart + spanPart
        if (total <= 0.0) {
            return 0.0
        }
        return countPart / total
    }
}

/** 方案对照条目：同一候选在两套方案下的名次，供注记层看排序换位。 */
data class PitchpipeSchemePair(
    val itemId: String,
    val countFirstRank: Int,
    val spanFirstRank: Int
)
