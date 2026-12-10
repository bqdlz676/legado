package io.legado.app.core.host.bridleweight

// 双权重排序包（bridleweight）：按可续航里程与周转次数两套权重给驿马排序，
// 输出 TopK 与逐条贡献分解（里程段占比、周转段占比）。纯 JVM 计算，非法输入返回错误码。

/**
 * 权重方案。
 * 两套方案可切：均衡方案两项各半，适合日常排班；里程优先方案抬高里程权重，
 * 适合长途急递。权重写在枚举里，调整方案只动枚举，不在排序逻辑里散改系数。
 */
enum class WeightScheme(
    val label: String,
    val rangeWeight: Double,
    val relayWeight: Double
) {
    /** 均衡：里程与周转各占一半。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 里程优先：里程占七成，周转占三成。 */
    RANGE_FIRST("里程优先", 0.7, 0.3)
}

/** 排序结果码：OK 为排序成功，其余为名册或参数非法情形。 */
enum class WeightCode {
    /** 排序成功。 */
    OK,

    /** 名册为空：无可排序对象。 */
    EMPTY_ROSTER,

    /** 里程非法：负值、NaN 或无穷。 */
    INVALID_RANGE,

    /** 周转次数非法：负值、NaN 或非有限值。 */
    INVALID_RELAY,

    /** TopK 非法：小于一或超出可解释范围。 */
    INVALID_TOPK,

    /** 标识非法：马匹编号为空。 */
    INVALID_ID
}

/** 待排序驿马：id 为唯一编号，rangeKm 为可续航里程，relayCount 为周转次数。 */
data class WeightHorse(
    val id: String,
    val rangeKm: Double,
    val relayCount: Int
)

/**
 * 单条得分与贡献分解。
 * score 为加权总分；rangeShare / relayShare 为两段贡献在总分中的占比，
 * 二者之和在 score 为正时等于一；rank 为排序后的名次（从一起）。
 */
data class WeightScore(
    val horseId: String,
    val score: Double,
    val rangeShare: Double,
    val relayShare: Double,
    val rangeWeight: Double,
    val relayWeight: Double,
    val rank: Int
)

/**
 * 单条归一化明细：留存两项指标的归一化值与加权分量。
 * 为什么留明细：占比分解只给比例，归因时还需要看原始归一化水平，
 * 所以把归一化值与两段加权分量一并带出，便于复盘排序依据。
 */
data class WeightBreakdown(
    val horseId: String,
    val normRange: Double,
    val normRelay: Double,
    val rangePart: Double,
    val relayPart: Double
)

/** 得分等级：按加权总分分档，便于上层分层派差。 */
enum class WeightGrade(val label: String) {
    /** 上等：总分不低于七成五。 */
    A("上等"),

    /** 中等：总分五到七成五。 */
    B("中等"),

    /** 下等：总分低于五成。 */
    C("下等")
}

/** 榜单摘要：条数、平均分、分差与头名编号，供列表卡片一次性展示。 */
data class RankSummary(
    val count: Int,
    val averageScore: Double,
    val spread: Double,
    val topId: String
)

/** 两套方案对照：各自头名与名次互换条数，用于评估方案差异。 */
data class SchemeCompare(
    val balancedTopId: String,
    val rangeFirstTopId: String,
    val swapCount: Int
)

/** 排序状态：带 TopK 得分列表、所用方案与结果码。 */
data class WeightState(
    val scores: List<WeightScore>,
    val scheme: WeightScheme,
    val code: WeightCode,
    val message: String
)

/** 事件契约：一次排序被提交，或状态复位。 */
sealed class WeightEvent {
    /** 名册与方案被提交排序。 */
    data class RankSubmitted(val horseCount: Int, val scheme: WeightScheme) : WeightEvent()

    /** 状态复位。 */
    data object Reset : WeightEvent()
}

/** 宿主动作：按方案与 TopK 排序，或复位。 */
sealed class WeightHostAction {
    /** 提交名册排序。 */
    data class Rank(val horses: List<WeightHorse>, val scheme: WeightScheme, val topK: Int) :
        WeightHostAction()

    /** 复位。 */
    data object Reset : WeightHostAction()
}
