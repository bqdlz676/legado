package io.legado.app.core.host.scoopweight

/**
 * 器物双权重排序模型（weight 包）。
 * 排序同时看承重与精度两条线；总分拆成承重段与精度段，便于逐条复核贡献来源。
 */

/** 方案 A：承重优先，承重权重 0.7、精度权重 0.3。 */
const val SCHEME_LOAD_FIRST = "A"

/** 方案 B：精度优先，承重权重 0.3、精度权重 0.7。 */
const val SCHEME_PRECISION_FIRST = "B"

/** 精度分满分：入参精度按 0..100 录入，归一化时除 100。 */
const val PRECISION_FULL_SCORE = 100.0

/**
 * 待排序器物。
 *
 * @param id 器物标识，用于回链与 TopK 展示。
 * @param loadKg 承重能力（千克）；越大越能扛。
 * @param precisionScore 精度评分（0..100）；越大越精。
 */
data class ScoopWeightItem(
    val id: String,
    val loadKg: Double,
    val precisionScore: Double,
)

/**
 * 单条排序结果，含贡献分解。
 *
 * @param item 原始器物。
 * @param loadNorm 承重归一化值（0..1）。
 * @param precNorm 精度归一化值（0..1）。
 * @param loadSegment 承重段得分 = 承重权重 × loadNorm。
 * @param precSegment 精度段得分 = 精度权重 × precNorm。
 * @param totalScore 总分 = 承重段 + 精度段。
 * @param rank 名次，1 起；未入 TopK 的条目也带全表名次。
 */
data class ScoopWeightRanked(
    val item: ScoopWeightItem,
    val loadNorm: Double,
    val precNorm: Double,
    val loadSegment: Double,
    val precSegment: Double,
    val totalScore: Double,
    val rank: Int,
)

/**
 * 权重方案：两套可切，权重之和恒为 1，保证总分量纲一致、两方案可比。
 */
data class ScoopWeightScheme(
    val code: String,
    val label: String,
    val wLoad: Double,
    val wPrecision: Double,
) {
    /** 权重和自检：设计上恒为 1；留作调用侧兜底断言依据。 */
    val weightSum: Double
        get() = wLoad + wPrecision
}

/** 内置两套方案常量；新增方案在此登记，Host 按 code 取用。 */
val BUILTIN_SCHEMES: List<ScoopWeightScheme> = listOf(
    ScoopWeightScheme(SCHEME_LOAD_FIRST, "承重优先", wLoad = 0.7, wPrecision = 0.3),
    ScoopWeightScheme(SCHEME_PRECISION_FIRST, "精度优先", wLoad = 0.3, wPrecision = 0.7),
)

/**
 * 单件贡献分解快照。
 * 承重占比与精度占比合计为 1，用来回答“这件器物主要靠哪一段上榜”。
 */
data class SegmentBreakdown(
    val loadShare: Double,
    val precShare: Double,
) {
    /** 两段占比之和；设计上恒为 1，留作兜底校验依据。 */
    val shareSum: Double
        get() = loadShare + precShare
}

/** 方案 code 的合法集合；未知 code 一律回退承重优先，不抛异常。 */
fun knownSchemeCodes(): Set<String> = BUILTIN_SCHEMES.map { it.code }.toSet()
