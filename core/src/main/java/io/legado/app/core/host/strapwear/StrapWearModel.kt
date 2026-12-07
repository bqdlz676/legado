package io.legado.app.core.host.strapwear

/**
 * 双权重排序模型：屐品按耐踏指数与耗木量两路加权打分，出 TopK 与逐条贡献分解。
 * 耐踏指数越高越好，耗木量越低越好；两套权重方案可切。
 * 本件只规约条目、方案与回执码，排序算法在宿主件。
 */

/** 权重方案：均衡两路并重；省木优先抬高耗木路权重，牺牲部分耐踏换取省料。 */
enum class WeightScheme(val label: String) {
    BALANCED("均衡"),
    WOOD_SAVER("省木优先")
}

/** 排序回执码：空表、非法条目等支路不抛异常，按码分流。 */
enum class RankCode {
    OK,             // 条目可算，排序与贡献分解有效
    EMPTY_INPUT,    // 入参屐品清单为空，无可排对象
    INVALID_ITEM,   // 有条目指数非有限或为负，先拦不混排
    BAD_TOP_K       // TopK 取值非法（非整数区间），由宿主钳位或回执
}

/** 屐品条目：id 消歧用，durability 耐踏指数 0–100，woodCost 耗木量（越大越费料）。 */
data class ClogItem(
    val id: String,
    val durability: Double,
    val woodCost: Double
)

/** 单条排序结果：score 为加权总分，两路占比为该条目得分的贡献分解。 */
data class RankedEntry(
    val id: String,
    val rank: Int,
    val score: Double,
    val durabilityShare: Double,
    val woodShare: Double
)

/** 排序汇总回执：entries 为 TopK 结果，code/reason 带支路说明。 */
data class RankResult(
    val entries: List<RankedEntry>,
    val scheme: WeightScheme,
    val code: RankCode,
    val reason: String
)

/** 单条得分分解：两路分量与总分分开记，占比由 Host 再除总分，便于对账。 */
data class ScoreBreakdown(
    val durabilityPart: Double,
    val woodPart: Double,
    val score: Double
)

/** 方案权重对：两路权重和恒为 1，供上层读权重做敏感性对照。 */
data class SchemeWeights(
    val durabilityWeight: Double,
    val woodWeight: Double
)

/** 排序提示码：与 RankCode 对应，给界面/注记一个稳定的支路文案键。 */
enum class RankingNotice(val text: String) {
    RANKED("已按双权重排序"),
    EMPTY("屐品清单为空"),
    INVALID("含非法条目，不混排"),
    BAD_K("TopK 取值非法")
}

/** 归一化口径说明：两路都落到 0–1 且越大越好；极值相等取中性满分，防全等清单被压末位。 */
object NormalizationDoc {
    /** 归一化下限：最差一档取 0.0。 */
    const val RANGE_MIN = 0.0
    /** 归一化上限：最好一档取 1.0。 */
    const val RANGE_MAX = 1.0
    /** 极值相等时的中性值：无差异项取满分，不压到 0 分。 */
    const val FLAT_NEUTRAL = 1.0
}

/** 贡献行：单条排序结果的轻量视图，只带 id、总分与两路占比，供列表直出。 */
data class ContributionRow(
    val id: String,
    val score: Double,
    val durabilityShare: Double,
    val woodShare: Double
)

/** 方案汇总：方案名、两路权重与本次条目数，供排序结果头部注记。 */
data class SchemeSummary(
    val scheme: WeightScheme,
    val durabilityWeight: Double,
    val woodWeight: Double,
    val entryCount: Int
)

/** 权重口径：两路权重和为 1，便于占比分解直接对账。 */
object StrapWearSpec {
    /** 均衡方案：耐踏与省木各占一半，两路等权。 */
    const val BALANCED_DURABILITY_WEIGHT = 0.5
    const val BALANCED_WOOD_WEIGHT = 0.5

    /** 省木优先方案：耐踏降到三成，省木提到七成；料紧时优先保省料。 */
    const val WOOD_SAVER_DURABILITY_WEIGHT = 0.3
    const val WOOD_SAVER_WOOD_WEIGHT = 0.7

    /** 取方案对应耐踏路权重。 */
    fun durabilityWeight(scheme: WeightScheme): Double = when (scheme) {
        WeightScheme.BALANCED -> BALANCED_DURABILITY_WEIGHT
        WeightScheme.WOOD_SAVER -> WOOD_SAVER_DURABILITY_WEIGHT
    }

    /** 取方案对应耗木路权重；两路权重之和恒为 1。 */
    fun woodWeight(scheme: WeightScheme): Double = when (scheme) {
        WeightScheme.BALANCED -> BALANCED_WOOD_WEIGHT
        WeightScheme.WOOD_SAVER -> WOOD_SAVER_WOOD_WEIGHT
    }

    /** 整组权重打包：两路一并带出，避免上层分别取数时漏对账权重和。 */
    fun weightsOf(scheme: WeightScheme): SchemeWeights {
        return SchemeWeights(
            durabilityWeight = durabilityWeight(scheme),
            woodWeight = woodWeight(scheme)
        )
    }
}
