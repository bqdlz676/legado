package io.legado.app.core.host.sealweight

/**
 * 线路双权重排序模型：程距与时限两个维度加权合成总分，输出 TopK 与贡献分解。
 * 排序取向：分数越低越优先；两个维度都做批次内 min-max 归一化，消除量纲差异。
 */

/**
 * 候选线路：routeId 回源单号，miles 为里程（里），deadlineHours 为可用时限（小时）。
 * 时限越紧（数值越小）在时限维度越占优，与里程方向一致，归一化无需反向。
 */
data class WeightRoute(
    val routeId: String,
    val miles: Double,
    val deadlineHours: Double
)

/**
 * 两套可切权重方案。
 * DISTANCE_FIRST 程距优先：长途择线以少走路为主，时限只作修正；
 * TIME_FIRST 时限优先：急件以赶时间为主，里程只作修正。
 * 权重之和恒为 1，保证总分仍落在归一化量纲内。
 */
enum class WeightScheme(
    val distanceWeight: Double,
    val timeWeight: Double,
    val label: String
) {
    DISTANCE_FIRST(0.7, 0.3, "程距优先"),
    TIME_FIRST(0.3, 0.7, "时限优先")
}

/**
 * 贡献分解：distancePart 为程距维度加权后的得分，timePart 为时限维度加权后的得分，
 * totalScore 为两者之和。保留分解是为了回查每条线路“凭什么排前面”。
 */
data class WeightContribution(
    val distancePart: Double,
    val timePart: Double,
    val totalScore: Double,
    val distanceShare: Double,
    val timeShare: Double
)

/**
 * 分数档位：按归一化总分落三档，供线路标签与着色直接取用。
 * 上界为经验分位，越靠前越优先；档位只做展示，不改变排序结果。
 */
enum class ScoreBand(
    val label: String,
    val upperBound: Double
) {
    PREFERRED("优先", 0.34),
    STANDARD("可选", 0.67),
    RESERVE("备选", 1.0)
}

/** 权重口径边界：单维权重落在 0 到 1 之间，两套预设之和恒为 1。 */
object WeightLimits {
    const val MIN_WEIGHT = 0.0
    const val MAX_WEIGHT = 1.0
}

/** 一条排好序的线路：rank 从 1 起，score 越低越靠前。 */
data class RankedRoute(
    val rank: Int,
    val routeId: String,
    val score: Double,
    val contribution: WeightContribution
)

/**
 * 排序结果。非法入参回错误码，ranking 与 topK 为空表而非 null；
 * scheme 字段记录本次用的是哪套权重，便于两套方案对照。
 */
data class WeightResult(
    val code: WeightErrorCode,
    val scheme: WeightScheme,
    val ranking: List<RankedRoute>,
    val topK: List<RankedRoute>
) {
    val isOk: Boolean
        get() = code == WeightErrorCode.OK
}

/** 排序错误码；校验顺序：先空表，再数值有限性，再方向，最后 K 值合法性。 */
enum class WeightErrorCode {
    OK,
    EMPTY,
    NON_FINITE,
    NEGATIVE_MILES,
    NEGATIVE_DEADLINE,
    INVALID_K
}
