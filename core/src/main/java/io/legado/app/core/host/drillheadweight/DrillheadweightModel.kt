package io.legado.app.core.host.drillheadweight

/**
 * 玉作—琢磨阶—双权重排序模型。
 * 为什么单独建模：玉件按成器率与工时双指标排序，入参件、权重方案、
 * 得分与逐条贡献分解各自成数据类，便于 TopK 输出与占比断言。
 * 适用条件：成器率 0–1、工时为正；非法值在 Host 内兜底，不抛异常。
 */

/** 权重方案：两套可切换，权重之和恒为 1，保证得分落在归一化量纲内。 */
enum class WeightScheme(
    val label: String,
    val yieldWeight: Double,
    val hourWeight: Double
) {
    // 均衡：成器与工时各占一半，兼顾出成与工效
    BALANCED("均衡", 0.5, 0.5),

    // 成器优先：抬高成器率权重，工时让步，适合料贵工廉的场景
    YIELD_FIRST("成器优先", 0.7, 0.3)
}

/** 待排序玉件：pieceId 唯一标识，yieldRate 成器率，workHours 琢磨工时。 */
data class DrillheadweightItem(
    val pieceId: String,
    val yieldRate: Double,
    val workHours: Double
)

/**
 * 单件得分与贡献分解。
 * yieldShare/hourShare 为两段在总分中的占比，和为 1；
 * 得分非正时两段占比记零，避免除零出现 NaN。
 */
data class DrillheadweightScore(
    val pieceId: String,
    val score: Double,
    val yieldShare: Double,
    val hourShare: Double,
    val normYield: Double,
    val normHourTerm: Double,
    val rank: Int
)

/** 排序结果：方案名、总件数、TopK 列表与全量有序列表。 */
data class DrillheadweightRanking(
    val scheme: String,
    val total: Int,
    val topK: List<DrillheadweightScore>,
    val all: List<DrillheadweightScore>
)

/** 归一化区间记录：保存全量样本的成器率与工时极值，供复核归一化口径。 */
data class DrillheadweightBounds(
    val minYield: Double,
    val maxYield: Double,
    val minHours: Double,
    val maxHours: Double
)

/** 方案工具：权重校验与文案说明，集中在一处避免 Host 重复写常量。 */
object DrillheadweightSchemes {

    /** 权重和是否为 1：浮点容差内视为归一，防止两套权重相加偏移量纲。 */
    fun isNormalized(scheme: WeightScheme): Boolean =
        kotlin.math.abs(scheme.yieldWeight + scheme.hourWeight - 1.0) <= 1e-9

    /** 方案一句话说明：供上层方案切换处展示取舍倾向。 */
    fun description(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "成器与工时等权，兼顾出成与工效"
        WeightScheme.YIELD_FIRST -> "抬高成器权重，工时让步，料贵工廉时使用"
    }
}
