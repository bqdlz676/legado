package io.legado.app.core.host.aromakeepweight

/**
 * 双权重批次排序（aromakeepweight）数据模型。
 * 按香气留存与耗炭两段贡献给焙茶批次打分排序，可在两套权重方案间切换。
 * 只做工艺注记，不与出汤、茶马包交叉引用。
 */

/**
 * 待排序批次。
 * @param batchId 批次编号
 * @param aromaRetention 香气留存评分 0..100，越高越好
 * @param charcoalKg 耗炭量 kg，越低越好
 */
data class AromakeepweightBatch(
    val batchId: String,
    val aromaRetention: Double,
    val charcoalKg: Double
)

/** 权重方案：两段权重之和为 1，便于贡献占比直接对照。 */
data class AromakeepweightScheme(
    val key: String,
    val label: String,
    val wAroma: Double,
    val wChar: Double
)

/**
 * 打分结果。
 * 贡献段为加权后的绝对贡献值；占比段为该段在总分中的份额，二者之和为 1。
 * aromaNorm 为归一后的香气原值，charScore 为归一取反后的耗炭原值，便于复盘两段底子。
 * valid 为 false 时 score 与占比均置 0，rank 置 -1，不参与名次。
 */
data class AromakeepweightScored(
    val batchId: String,
    val schemeKey: String,
    val valid: Boolean,
    val score: Double,
    val aromaNorm: Double,
    val charScore: Double,
    val aromaContribution: Double,
    val charcoalContribution: Double,
    val aromaShare: Double,
    val charcoalShare: Double,
    val rank: Int
)

/** 一批打分结果的汇总指标。 */
data class AromakeepweightStatsSnapshot(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val topBatchId: String,
    val avgAromaShare: Double,
    val avgCharcoalShare: Double,
    val schemeUsed: String
)

/** 双权重常量与方案登记。 */
object AromakeepweightConst {
    // 香气留存合法区间(分)：低于 0 或高于 100 视为录入错误。
    const val AROMA_MIN = 0.0
    const val AROMA_MAX = 100.0

    // 耗炭合法下限(kg)：耗炭不可能为负；上限仅作脏数据兜底，不限制正常大批次。
    const val CHARCOAL_MIN = 0.0
    const val CHARCOAL_MAX = 10000.0

    // 方案键：均衡两段各半；香气优先抬高香气段权重。
    const val SCHEME_BALANCED = "balanced"
    const val SCHEME_AROMA_FIRST = "aroma_first"

    // 无效名次占位，区别于首名 1。
    const val RANK_INVALID = -1

    // 两段权重和与 1 的允许偏差：方案登记时校验，超出视为配置错误。
    const val WEIGHT_SUM_TOLERANCE = 1e-9
}
