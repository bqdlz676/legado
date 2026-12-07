package io.legado.app.core.host.lacinghookweight

// 双权重排序层：承载待排花板、权重方案、归一化与贡献分解、排序条目及 TopK 结果，纯数据结构。

/**
 * 权重方案：两套可切换。
 * BALANCED 纹样与耗时各半，用于均衡选型；PATTERN_FIRST 纹样占七，用于优先保花型表现。
 */
enum class WeightScheme(
    val code: String,
    val label: String,
    val patternWeight: Double,
    val timeWeight: Double
) {
    BALANCED("balanced", "均衡", 0.5, 0.5),
    PATTERN_FIRST("pattern_first", "纹样优先", 0.7, 0.3)
}

/**
 * 待排花板：标识、纹样数、换板耗时（秒）。
 * 入参合法性由宿主在排序前清洗，模型本身不做平台校验。
 */
data class WeightItem(
    val id: String,
    val patterns: Int,
    val swapSeconds: Double
)

/**
 * 排序条目：排名、综合得分、归一化纹样、归一化耗时、两段贡献额与占比、原始数值。
 * 占比用于逐条贡献分解：说明该板得分主要由花型还是由省时贡献；
 * 归一化值与贡献额一并留存，便于审计权重方案是否被合理套用。
 */
data class RankedEntry(
    val rank: Int,
    val id: String,
    val score: Double,
    val normPattern: Double,
    val normTime: Double,
    val patternContrib: Double,
    val timeContrib: Double,
    val patternShare: Double,
    val timeShare: Double,
    val rawPatterns: Int,
    val rawSwapSeconds: Double
)

/**
 * 排序结果：全量条目、TopK 条目、所用方案代码与两套权重、总数。
 * 空输入返回空列表结果，不返回 null。
 */
data class WeightResult(
    val entries: List<RankedEntry>,
    val topK: List<RankedEntry>,
    val schemeCode: String,
    val schemeLabel: String,
    val patternWeight: Double,
    val timeWeight: Double,
    val totalCount: Int
)

/** 贡献主导分类：纹样主导、耗时主导、两段均衡，用于统计层归纳整批得分来源。 */
object ShareDominance {
    const val PATTERN_LED = "纹样主导"
    const val TIME_LED = "耗时主导"
    const val BALANCED = "两段均衡"
    /** 占比差小于此值视为两段均衡。 */
    const val TOLERANCE = 0.15
}
