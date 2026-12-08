package io.legado.app.core.host.pileweight

/**
 * pileweight 包：双权重排序。
 * 按单位产量与绒密两套权重给毯样打分排序，输出 TopK 与逐条贡献分解
 * （产量段占比、绒密段占比）。两套方案可切：均衡、绒密优先。
 * 纯函数计算；空态与非法入参用错误码表达，不抛异常。
 */

/** 毯样样本：id 为样号，yield 为单位产量，density 为绒密（密度口径）。 */
data class PileWeightSample(
    val id: String,
    val yield: Double,
    val density: Double
)

/**
 * 权重方案。
 * yieldWeight / densityWeight：两段权重，和为 1，便于占比分解直接归一。
 * BALANCED 均衡各占一半；DENSITY_FIRST 绒密优先，产量让到 0.35。
 */
enum class PileWeightScheme(val label: String, val yieldWeight: Double, val densityWeight: Double) {
    BALANCED("均衡", 0.5, 0.5),
    DENSITY_FIRST("绒密优先", 0.35, 0.65);

    /** 权重和校验：两套方案都必须归一到 1，占比分解才有确定口径。 */
    fun weightSum(): Double = yieldWeight + densityWeight
}

/** 排序配置：方案选择与 TopK 截断条数。 */
data class PileWeightConfig(val scheme: PileWeightScheme, val topK: Int)

/**
 * 单条排序结果。
 * score：综合得分，0..1。
 * normYield / normDensity：两段 min-max 归一值，0..1，供复核归一口径。
 * yieldPart / densityPart：两段加权后的得分分量，相加等于 score。
 * yieldShare / densityShare：产量段、绒密段在得分中的占比，二者和为 1。
 * rank：名次，从 1 起。
 */
data class PileWeightRank(
    val id: String,
    val score: Double,
    val normYield: Double,
    val normDensity: Double,
    val yieldPart: Double,
    val densityPart: Double,
    val yieldShare: Double,
    val densityShare: Double,
    val rank: Int
)

/**
 * 排序结果集合。
 * ok：是否有效；allRanked 为全量降序，topK 为截断后的前列。
 * errorCode：0 有效；其余见 [PileWeightCode]。
 */
data class PileWeightResult(
    val ok: Boolean,
    val allRanked: List<PileWeightRank>,
    val topK: List<PileWeightRank>,
    val errorCode: Int
)

/** 错误码常量：Host 与测试同一口径判定。 */
object PileWeightCode {
    /** 有效。 */
    const val OK = 0
    /** 有效别名：兼容历史调用名 ERR_OK。 */
    const val ERR_OK = OK
    /** 样本列表为空，无可排序对象。 */
    const val ERR_EMPTY = 1
    /** 样本含非有限值（NaN 或 ±Infinity），无法归一化。 */
    const val ERR_NAN = 2
    /** TopK 为负，截断口径非法。 */
    const val ERR_INVALID_K = 3
}

/**
 * 汇总指标：得分均值、极值、前列样号与方案对比。
 * schemeDelta：绒密优先方案相对均衡方案的均分差，正表示绒密优先整体拉高了得分。
 * schemeRankFlip：两套方案下名次发生变化的样本条数，反映权重取向对排序的扰动。
 * aboveMeanCount：得分高于均值的样本条数。
 */
data class PileWeightSummary(
    val sampleCount: Int,
    val meanScore: Double,
    val maxScore: Double,
    val minScore: Double,
    val topIds: List<String>,
    val aboveMeanCount: Int,
    val meanYieldShare: Double,
    val meanDensityShare: Double,
    val scoreSpread: Double,
    val shareBalance: Double,
    val monotonic: Boolean,
    val topKSize: Int,
    val schemeDelta: Double,
    val schemeRankFlip: Int
)
