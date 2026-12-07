package io.legado.app.core.host.kojiweight

/**
 * 待排序批次记录：批次号、出品率（归一到 0..1 的比率）、陈酿时长（天）。
 * 为什么陈酿用 Long：天数是整数量，避免浮点累计误差；负值在宿主侧钳到零并计入无效计数。
 */
data class BatchRecord(
    val batchId: String,
    val yieldRate: Double,
    val agingDays: Long
)

/** 两套权重方案：均衡段出品与陈酿各半；出品优先段向出品率倾斜。 */
enum class WeightScheme {
    BALANCED,
    YIELD_FIRST
}

/** 排序错误码：OK 有记录可排，EMPTY_INPUT 为空清单，宿主返空列表不抛异常。 */
enum class WeightErrorCode {
    OK,
    EMPTY_INPUT
}

/**
 * 单条排序结果：总分、出品段原始得分、陈酿段原始得分、两段占比、综合名次、两段各自名次、百分位。
 * 为什么保留两段明细：上层要逐条展示贡献分解，只给总分无法回看到段贡献；两段名次看长板短板。
 */
data class WeightedEntry(
    val batchId: String,
    val totalScore: Double,
    val yieldSegment: Double,
    val agingSegment: Double,
    val yieldShare: Double,
    val agingShare: Double,
    val rank: Int,
    val yieldRank: Int,
    val agingRank: Int,
    val scorePercentile: Double
)

/** 排序结果：所用方案、TopK 清单、全量清单、无效记录数与错误码；空输入时两清单均为空列表。 */
data class WeightResult(
    val scheme: WeightScheme,
    val topK: List<WeightedEntry>,
    val all: List<WeightedEntry>,
    val invalidCount: Int,
    val errorCode: WeightErrorCode
)

/**
 * 两套方案对比：各自全量顺序、顺序是否发生变化、榜首批次与领先方案。
 * 为什么单独成结果：派单复盘要看换权重口径后榜单怎么动，对比结论不能只靠上层 diff。
 */
data class SchemeComparison(
    val balancedOrder: List<WeightedEntry>,
    val yieldFirstOrder: List<WeightedEntry>,
    val orderChanged: Boolean,
    val topBatch: String,
    val schemeLeader: WeightScheme
)

/** 排序字段选择：综合总分、出品段得分、陈酿段得分，三套口径供清单切换排序主轴。 */
enum class SortField {
    TOTAL,
    YIELD_SEGMENT,
    AGING_SEGMENT
}

/**
 * 单批次两段对比：两套方案下的总分、长板判断（出品段领先或陈酿段领先）。
 * 为什么保留两套分数：复盘时要看出品优先方案给该批次抬了多少分，单看综合名次回推不出幅度。
 */
data class SegmentReport(
    val batchId: String,
    val balancedScore: Double,
    val yieldFirstScore: Double,
    val yieldLead: Boolean,
    val agingLead: Boolean
)

/** 权重阶段对外状态四态 sealed：Ready 排序完成，Degraded 空输入兜底，Empty 未执行，Failed 入参不成立。 */
sealed interface WeightState {
    data object Ready : WeightState
    data object Degraded : WeightState
    data object Empty : WeightState
    data object Failed : WeightState
}
