package io.legado.app.core.host.smokeweight

/**
 * 双权重方案。
 * FLAME_FIRST 偏重香气度数：浓度权重 0.6，燃速权重 0.4；
 * SMOKE_FIRST 偏重燃速耐受：浓度权重 0.4，燃速权重 0.6。
 * 两套权重可在宿主入口切换，排序口径随之整体更换。
 */
enum class WeightScheme(
    val fragranceWeight: Double,
    val burnRateWeight: Double
) {
    FLAME_FIRST(0.6, 0.4),
    SMOKE_FIRST(0.4, 0.6);

    /** 权重和恒为 1，归一化后两部分贡献相加即总分。 */
    fun weightSum(): Double = fragranceWeight + burnRateWeight

    /** 方案中文名，供结果外壳与统计展示使用。 */
    fun displayName(): String = when (this) {
        FLAME_FIRST -> "偏重香气"
        SMOKE_FIRST -> "偏重燃速"
    }
}

/** 排序错误码：空表、非法 K、条目全部无效三类分开计数。 */
enum class SmokeWeightError {
    OK,
    ERR_EMPTY,
    ERR_INVALID_K,
    ERR_ALL_INVALID
}

/** 条目被筛除的原因；合法条目记 ELIGIBLE，其余三类对应不同脏数据。 */
enum class DropReason {
    ELIGIBLE,
    DROPPED_NAN,
    DROPPED_INFINITE,
    DROPPED_NEGATIVE
}

/**
 * 香品条目：id 标识，fragrance 为香气度数（越高越浓），burnRate 为燃速耐燃度（越高越耐久）。
 * 数值合法性在 Host 侧筛除，模型不承担校验。
 */
data class SmokeItem(
    val id: String,
    val fragrance: Double,
    val burnRate: Double
)

/**
 * 单条排序结果：rank 从 1 起；composite 为合成总分；
 * fragranceShare 与 burnRateShare 为两套贡献分解，相加等于 composite；
 * normF / normB 为两项归一值，便于复核权重落点；
 * percentF / percentB 为贡献占总分的百分比分量；scheme 记录本条由哪套权重算出。
 */
data class SmokeRank(
    val rank: Int,
    val id: String,
    val composite: Double,
    val fragranceShare: Double,
    val burnRateShare: Double,
    val normFragrance: Double,
    val normBurnRate: Double,
    val percentFragrance: Double,
    val percentBurnRate: Double,
    val scheme: WeightScheme
)

/**
 * 排序结果外壳：ranks 为 TopK 序列；eligibleCount 为通过合法性筛除的条目数；
 * droppedCount 为被筛除条目数；errorCode 非 OK 时 ranks 为空列表，对象本身恒为非空。
 */
data class SmokeWeightResult(
    val ranks: List<SmokeRank>,
    val errorCode: SmokeWeightError,
    val scheme: WeightScheme,
    val eligibleCount: Int,
    val droppedCount: Int
)

/** 一次排序的摘要：榜首、均分、参与规模，供列表页快速呈现而不必展开全量名次。 */
data class SmokeSummary(
    val topId: String,
    val topComposite: Double,
    val averageComposite: Double,
    val eligibleCount: Int,
    val scheme: WeightScheme
)

/** 归一化与打分的纯函数集中在此，Host 只做筛除、排序与统计。 */
internal object SmokeWeightMath {

    /** 条目合法性细分：返回筛除原因，ELIGIBLE 表示可进打分。 */
    fun reason(item: SmokeItem): DropReason {
        if (item.fragrance.isNaN() || item.burnRate.isNaN()) return DropReason.DROPPED_NAN
        if (!item.fragrance.isFinite() || !item.burnRate.isFinite()) return DropReason.DROPPED_INFINITE
        if (item.fragrance < 0.0 || item.burnRate < 0.0) return DropReason.DROPPED_NEGATIVE
        return DropReason.ELIGIBLE
    }

    /** 条目合法：两个度量都有限且非负；NaN、无穷、负数均不进排序。 */
    fun isValid(item: SmokeItem): Boolean = reason(item) == DropReason.ELIGIBLE

    /**
     * 按最大值归一：最大值非正时返回 0，避免除零；
     * 为什么用最大值而非均值：香品之间只比相对高低，最大值归一让榜首恒为 1，贡献分解可读。
     */
    fun normalize(value: Double, maximum: Double): Double {
        if (!maximum.isFinite() || maximum <= 0.0) return 0.0
        return (value / maximum).coerceIn(0.0, 1.0)
    }

    /**
     * 合成总分与贡献分解：两部分权重各乘归一值，分量相加等于总分。
     * 适用条件：scheme 权重和为 1；若未来调权重，先回 WeightScheme 核对。
     */
    fun score(item: SmokeItem, maxFragrance: Double, maxBurnRate: Double, scheme: WeightScheme): ScoredParts {
        val normF = normalize(item.fragrance, maxFragrance)
        val normB = normalize(item.burnRate, maxBurnRate)
        val shareF = scheme.fragranceWeight * normF
        val shareB = scheme.burnRateWeight * normB
        val composite = shareF + shareB
        val percentF = if (composite > 0.0) shareF / composite else 0.0
        val percentB = if (composite > 0.0) shareB / composite else 0.0
        return ScoredParts(composite, shareF, shareB, normF, normB, percentF, percentB)
    }

    /** 打分中间产物：只在 Host 排序链路内传递，不对外暴露为外壳模型。 */
    data class ScoredParts(
        val composite: Double,
        val shareF: Double,
        val shareB: Double,
        val normF: Double,
        val normB: Double,
        val percentF: Double,
        val percentB: Double
    )
}
