package io.legado.app.core.host.oracleboneweight

/**
 * 卦序双权重排序（weight）的数据模型：变数与卦画笔画两套权重，可切换可分解。
 * 为什么保留两套分项分值：总分只够排序，分项分值才能追溯每一卦由哪一项贡献得分，
 * 便于复核口径。适用条件：条目为古籍卦目统计项，不做占断。
 */

/** 权重方案：只算变数、只算笔画、混合双权重，三者可在调用时切换。 */
enum class WeightScheme {
    /** 仅变数权重：得分全部来自成卦变动爻数。 */
    CHANGE_ONLY,

    /** 仅笔画权重：得分全部来自卦画笔画数。 */
    STROKE_ONLY,

    /** 混合权重：变数与笔画按固定系数加权求和。 */
    MIXED
}

/** 排序条目：卦目标识、名称、变数与笔画两项原始计数。 */
data class WeightEntry(
    /** 卦目稳定标识，用于并列时的次序兜底。 */
    val hexagramId: String,

    /** 卦名文本。 */
    val name: String,

    /** 变数：成卦过程中变动爻相关计数，非负整数。 */
    val changeCount: Int,

    /** 笔画：卦画或卦名笔画统计数，非负整数。 */
    val strokeCount: Int
)

/** 排序后条目：总分与两项贡献分解，并列次序由 rank 标明。 */
data class WeightRanked(
    /** 原始条目。 */
    val entry: WeightEntry,

    /** 本次使用的权重方案。 */
    val scheme: WeightScheme,

    /** 总分，等于变数贡献加笔画贡献。 */
    val score: Double,

    /** 变数分项贡献。 */
    val changePart: Double,

    /** 笔画分项贡献。 */
    val strokePart: Double,

    /** 名次，从一起。 */
    val rank: Int
)

/** 排序口径常量：混合方案系数写死，集中放置便于核对与报告引用。 */
object WeightConvention {
    /** 混合方案变数系数。 */
    const val MIXED_CHANGE_WEIGHT = 0.6

    /** 混合方案笔画系数。 */
    const val MIXED_STROKE_WEIGHT = 0.4

    /** 默认 TopK 数目：调用方未指定时取全量前列。 */
    const val DEFAULT_TOP_K = 10
}

/** 单条目贡献分解行：总分、两项贡献与名次，供报告逐条追溯。 */
data class WeightContributionRow(
    /** 卦目标识。 */
    val hexagramId: String,

    /** 卦名。 */
    val name: String,

    /** 总分。 */
    val score: Double,

    /** 变数分项贡献。 */
    val changePart: Double,

    /** 笔画分项贡献。 */
    val strokePart: Double,

    /** 名次。 */
    val rank: Int
)

/** 排序出参：错误码、方案、TopK 明细与条目总数。 */
data class WeightOutcome(
    /** 错误码：零通过，一为空条目，二为 TopK 数目非法。 */
    val errorCode: Int,

    /** 本次排序采用的方案。 */
    val scheme: WeightScheme,

    /** 截断后的 TopK 明细。 */
    val topK: List<WeightRanked>,

    /** 参与排序的条目总数。 */
    val totalEntries: Int
)
