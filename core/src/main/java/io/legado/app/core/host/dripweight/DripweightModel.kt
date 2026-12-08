package io.legado.app.core.host.dripweight

/**
 * 双权重排序的输入与结果模型。
 *
 * 口径：每件烛台两条指标——承泪量（越高越好）与耗锡（越低越好）；
 * 两套权重方案可切：均衡方案两项各半，省锡方案压低承泪权重、抬高耗锡权重。
 *
 * 适用条件：工艺台次排序注记；指标为非负实数；排序只做台次比较，不折算金额。
 */

/** 权重方案枚举。weights 给出承泪段与耗锡段的权重，二者不必归一，归一在占比分解里另算。 */
enum class WeightScheme(val dripWeight: Double, val tinWeight: Double, val label: String) {
    /** 均衡方案：承泪与省锡各占一半，适合综合排榜。 */
    BALANCED(0.5, 0.5, "均衡"),

    /** 省锡优先方案：耗锡权重更高，优先排锡料省的台次。 */
    TIN_SAVING(0.35, 0.65, "省锡优先");

    /** 方案说明文字，供报告标注口径，避免两套方案被混读。 */
    fun describe(): String = "${label}方案：承泪权重 $dripWeight，耗锡权重 $tinWeight"
}

/**
 * 评分模型的饱和口径常量。
 * 为什么用饱和函数：线性加权会让最大单值压垮整榜；drip/(1+drip) 与 1/(1+tin)
 * 都压到 0–1 区间，再乘权重，排序对极端大单不敏感，台次比较更稳。
 */
object ScoreAssumption {
    /** 饱和分母偏移量：加 1 避免零值除零，同时让小指标变化更平缓。 */
    const val SATURATION_OFFSET = 1.0

    /** 占比判定容差：总分贴零时不做占比除法。 */
    const val EPS = 1.0e-6
}

/** 占比与得分的理论区间口径，供边界校验与报告标注使用。 */
object ScoreRange {
    /** 占比下限：两段都为零时贴此值。 */
    const val MIN_SHARE = 0.0

    /** 占比上限：一段独得全分时贴此值。 */
    const val MAX_SHARE = 1.0
}

/** 待排序的单件烛台指标。 */
data class DripItem(
    /** 台次标识，用于回源与同分兜底排序。 */
    val id: String,
    /** 承泪量：承接烛泪的相对多少，越高越好。 */
    val drip: Double,
    /** 耗锡：浇座耗锡相对多少，越低越好。 */
    val tin: Double
)

/**
 * 排序后的单件评分分解。
 * 两段分值与占比同时保留，便于台账看清一件台次的得分来自承泪还是省锡。
 */
data class ScoredItem(
    /** 台次标识。 */
    val id: String,
    /** 原始承泪量。 */
    val drip: Double,
    /** 原始耗锡。 */
    val tin: Double,
    /** 综合得分，越高越靠前。 */
    val score: Double,
    /** 承泪段分值（未归一）。 */
    val dripSegment: Double,
    /** 耗锡段分值（未归一）。 */
    val tinSegment: Double,
    /** 承泪段占比：承泪分值占两段之和的比例；总分贴零时为 0.0。 */
    val dripShare: Double,
    /** 耗锡段占比：耗锡分值占两段之和的比例；总分贴零时为 0.0。 */
    val tinShare: Double,
    /** 指标是否有效；无效件不参与排序，但仍在结果中留痕。 */
    val valid: Boolean,
    /** 名次（1 起）；无效件为 0。 */
    val rank: Int
)

/** 一次排序的完整结果：含全量分解、TopK 与方案名。 */
data class RankResult(
    /** 使用的权重方案。 */
    val scheme: WeightScheme,
    /** 输入台次总数，含无效。 */
    val total: Int,
    /** 无效台次数。 */
    val invalidCount: Int,
    /** 有效台次按得分降序的全量分解。 */
    val ranked: List<ScoredItem>,
    /** 排名前列的台次；按调用方给定 K 截取。 */
    val topK: List<ScoredItem>
) {
    /** 方案口径说明文字，与 scheme 枚举保持一致。 */
    val schemeDescription: String
        get() = scheme.describe()
}
