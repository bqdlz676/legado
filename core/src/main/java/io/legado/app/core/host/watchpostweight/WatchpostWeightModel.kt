package io.legado.app.core.host.watchpostweight

/**
 * 烽燧线路候选。
 * id 为线路标识；distanceKm 为接力距离，delaySeconds 为传递时延。
 */
data class WeightRoute(
    val id: String,
    val distanceKm: Double,
    val delaySeconds: Double
)

/**
 * 两套权重方案，可在 Host 入口切换。
 * EQUAL 等权均衡：距离与时延各占一半；
 * LATENCY_FIRST 时延优先：时延权重更高，适合军情急递。
 * 权重之和为 1，保证总分落在 0~1 区间。
 */
enum class WeightScheme(val label: String, val wDist: Double, val wDelay: Double) {
    EQUAL("等权均衡", 0.5, 0.5),
    LATENCY_FIRST("时延优先", 0.35, 0.65);

    companion object {
        /** 按名称反查；查不到回退等权，保证方案可切永不悬空。 */
        fun fromName(name: String): WeightScheme =
            values().firstOrNull { it.label == name || it.name == name } ?: EQUAL
    }
}

/**
 * 排序后的线路得分。
 * distPart / delayPart 为双权重逐条贡献分解；valid=false 时得分 -1、名次 0。
 */
data class ScoredRoute(
    val id: String,
    val scheme: String,
    val totalScore: Double,
    val distPart: Double,
    val delayPart: Double,
    val rank: Int,
    val valid: Boolean
)

/**
 * 单方案批量汇总。
 * bestId 为榜首线路，空批为空串；part 均值仅按有效条目计算。
 */
data class WeightSummary(
    val scheme: String,
    val total: Int,
    val validCount: Int,
    val avgScore: Double,
    val bestId: String,
    val avgDistPart: Double,
    val avgDelayPart: Double
)

/**
 * 归一化中间结果：距离与时延先除批内最大值，保留归一值供分解复盘。
 * 归一值为 0~1，越小越优；max 为 0 时归一值取 0，避免除零。
 */
data class NormalizedRoute(
    val id: String,
    val distNorm: Double,
    val delayNorm: Double,
    val distPart: Double,
    val delayPart: Double,
    val totalScore: Double
)

/**
 * 得分档位：按总分落档，供展示层分层着色。
 * minScore 为档下界，从高到低匹配。
 */
enum class ScoreBand(val label: String, val minScore: Double) {
    TOP("首选", 0.7),
    USABLE("可用", 0.4),
    WEAK("勉强", 0.0)
}

/**
 * 两方案排名对照：记录同一线路在两套方案下的名次与名次差。
 * rankDelta 为等权名次减时延优先名次，正数表示时延优先方案把它排得更前。
 */
data class SchemeMatch(
    val id: String,
    val equalRank: Int,
    val latencyRank: Int,
    val rankDelta: Int
)

/** 路线简评：名次、总条数与档位评语，供榜单直接渲染。 */
data class RouteReview(
    val id: String,
    val rank: Int,
    val total: Int,
    val comment: String
)
