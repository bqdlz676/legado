package io.legado.app.core.host.impressionweight

/**
 * 双权重排序（weight）数据模型。
 * 口径：按版片印张数与成品率双权重综合排序，逐条分解两段贡献；两套权重方案可切换。
 */

/** 待排序版片：id 为版片编号，impressions 为累计印张数，yield 为成品率（0–1 口径）。 */
data class ImpressionPlate(
    val id: String,
    val impressions: Double,
    val yield: Double
)

/** 权重方案：均衡两段各半；成品率优先向成品率倾斜，印张数只作辅助项。 */
enum class WeightScheme(
    val label: String,
    val impressionWeight: Double,
    val yieldWeight: Double
) {
    BALANCED("均衡", 0.5, 0.5),
    YIELD_FIRST("成品率优先", 0.35, 0.65)
}

/**
 * 逐条得分与贡献分解。
 * impressionShare 为印张段加权贡献，yieldShare 为成品率段加权贡献，二者之和即 score。
 */
data class ImpressionScore(
    val id: String,
    val impressions: Double,
    val yield: Double,
    val impressionShare: Double,
    val yieldShare: Double,
    val score: Double,
    val rank: Int
)

/** 排序结果：entries 为全量有序表，topK 为前 K 条；code 标注入参整体状况。 */
data class ImpressionRanking(
    val scheme: WeightScheme,
    val code: Int,
    val note: String,
    val entries: List<ImpressionScore>,
    val topK: List<ImpressionScore>
)

/** 两方案对比结论：榜首是否一致、榜首得分差、名次翻转条数，供方案选型参考。 */
data class SchemeVerdict(
    val balancedWinner: String,
    val yieldFirstWinner: String,
    val sameWinner: Boolean,
    val topScoreDelta: Double,
    val rankFlipCount: Int
)

/** 排序错误码：0 全部有效，1 部分条目非法已剔除，2 空表或全部非法。 */
object ImpressionWeightCode {
    const val OK = 0
    const val PARTIAL_INVALID = 1
    const val ALL_INVALID = 2
}
