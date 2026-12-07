package io.legado.app.core.host.figurineweight

/**
 * 双权重排序域模型：成品率与工时两项指标加权，输出俑品名次与贡献分解。
 * 为什么单独成层：权重方案与指标区间属于口径事实，集中在 Model 写死，
 * Host 负责归一化与排序，Stats 负责跨条汇总。
 * 适用条件：仅做成品俑品的排序注记，不接拍卖估价或产量预测。
 */

/** 指标合法区间：成品率 0..1；工时非负。越界条目不参与排序，单独计为非法。 */
object WeightBounds {
    const val YIELD_MIN = 0.0
    const val YIELD_MAX = 1.0
    const val HOURS_MIN = 0.0
}

/** 错误码：0 成功；301 条目非法（由 Host 过滤，不进入名次表）。 */
object WeightCode {
    const val OK = 0
    const val ERR_INVALID_ITEM = 301
}

/**
 * 两套可切权重方案。
 * BALANCED 均衡：成品率与工时各占一半，适用于常规排产；
 * YIELD_FIRST 成品优先：成品率占七成、工时占三成，适用于精品赶单。
 * 权重之和固定为 1，保证贡献分解可归一到同一总分。
 */
enum class WeightScheme(
    val yieldWeight: Double,
    val hourWeight: Double,
    val label: String,
    val description: String
) {
    BALANCED(0.5, 0.5, "均衡方案", "成品率与工时各半，适用常规排产"),
    YIELD_FIRST(0.7, 0.3, "成品优先", "成品率占七成，适用精品赶单");
}

/** 待排序俑品条目：成品率为百分数折算后的小数，工时为单件耗时小时数。 */
data class WeightItem(
    val id: String,
    val name: String,
    val yieldRate: Double,
    val laborHours: Double
)

/** 单条名次记录：贡献分解含两段绝对值与占比，占比在总分为零时回落 0。 */
data class WeightRecord(
    val rank: Int,
    val id: String,
    val name: String,
    val score: Double,
    val yieldContrib: Double,
    val hourContrib: Double,
    val yieldShare: Double,
    val hourShare: Double
)

/** 排序结果：完整名次表与 TopK 子表一并返回，避免调用方二次切片。 */
data class WeightRanking(
    val scheme: WeightScheme,
    val records: List<WeightRecord>,
    val topK: List<WeightRecord>,
    val validCount: Int,
    val invalidCount: Int
)
