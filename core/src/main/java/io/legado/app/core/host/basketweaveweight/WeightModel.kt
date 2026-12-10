package io.legado.app.core.host.basketweaveweight

/**
 * 权重方案枚举：两套可切换的双权重配比。
 * qtyWeight 为成品量段权重，fineWeight 为细度段权重，两者之和恒为 1。
 */
enum class WeightScheme(val label: String, val qtyWeight: Double, val fineWeight: Double) {
    /** 均衡方案：成品与细度各占一半，适合日常配料排序。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 细度优先方案：细度占大头，适合编精细花纹时优先挑细篾。 */
    FINENESS_FIRST("细度优先", 0.35, 0.65);

    companion object {
        /** 按名反查；缺项回退均衡方案，避免方案名脏数据导致空指针。 */
        fun fromName(name: String): WeightScheme =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

/** 待排序条目：一件成品对应的成品量与所用篾宽。 */
data class WeightItem(
    /** 条目编号，并列排序时按编号升序兜底，保证结果可复现。 */
    val id: String,
    /** 成品量：本件成品折算的用料件数，越大越优先。 */
    val finishedQty: Double,
    /** 篾宽：所用篾片宽度，毫米；越窄越细，细度得分越高。 */
    val stripWidthMm: Double
)

/** 排序后的单条结果：含两段得分、两段贡献占比与总分。 */
data class WeightRanked(
    /** 条目编号。 */
    val id: String,
    /** 成品段归一化得分，0 到 1。 */
    val qtyScore: Double,
    /** 细度段归一化得分，0 到 1。 */
    val fineScore: Double,
    /** 成品段贡献：qtyScore × 方案成品权重。 */
    val qtyShare: Double,
    /** 细度段贡献：fineScore × 方案细度权重。 */
    val fineShare: Double,
    /** 总分：两段贡献之和。 */
    val totalScore: Double,
    /** 名次，从 1 开始。 */
    val rank: Int,
    /** 成品段占自身总分之比，0 到 1；总分不可信时记零。 */
    val qtyWithin: Double = 0.0,
    /** 细度段占自身总分之比，0 到 1；总分不可信时记零。 */
    val fineWithin: Double = 0.0
)

/** 排序报告：方案、全量排序结果与 TopK 切片一次带出。 */
data class WeightReport(
    /** 本次排序采用的权重方案。 */
    val scheme: WeightScheme,
    /** 全量排序结果，按总分降序。 */
    val items: List<WeightRanked>,
    /** 前 K 名切片；K 超出条目数时即全量。 */
    val topK: List<WeightRanked>,
    /** 批次基准：最大成品量，用于追溯归一化分母。 */
    val qtyMax: Double = 0.0,
    /** 批次基准：最窄篾宽，毫米。 */
    val widthMin: Double = 0.0,
    /** 批次基准：最宽篾宽，毫米。 */
    val widthMax: Double = 0.0
)
