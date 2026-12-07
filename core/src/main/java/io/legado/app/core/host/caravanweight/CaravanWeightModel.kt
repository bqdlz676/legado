package io.legado.app.core.host.caravanweight

// 双权重排序（weight）：按茶量与马匹当量双维度给交易批次排序，纯计算不接 UI。
// 适用条件：每批同时给茶量（斤）与马匹当量（匹）；缺维度的批次走兜底口径，不参与排序。

/** 权重方案：BALANCED 双维各半；TEA_FIRST 茶量优先，马匹当量为辅。 */
enum class WeightScheme { BALANCED, TEA_FIRST }

/** 回执状态位：PLAIN 排序成立；EMPTY 无有效批次；INVALID 全批不可用。 */
enum class WeightMark { PLAIN, EMPTY, INVALID }

/** 交易批次：编号 + 茶量 + 马匹当量；编号只作并列次序与展示，不参与分值。 */
data class TradeBatch(
    val id: String,
    val tea: Double,
    val horse: Double,
)

/** 单批得分：总分与双段贡献分解；茶量段占比 + 马匹段占比在得分大于 0 时合为 1。 */
data class BatchScore(
    val id: String,
    val tea: Double,
    val horse: Double,
    val score: Double,
    val teaShare: Double,
    val horseShare: Double,
    val scheme: WeightScheme,
)

/** 排序回执：TopK 列表、两维合计、有效 / 无效批数与状态留痕。 */
data class WeightReport(
    val top: List<BatchScore>,
    val scheme: WeightScheme,
    val totalTea: Double,
    val totalHorse: Double,
    val validCount: Int,
    val invalidCount: Int,
    val mark: WeightMark,
)

/** 方案规格：一套权重的两段系数，落进数据对象供注记与测试逐字对账。 */
data class SchemeSpec(
    val scheme: WeightScheme,
    val teaWeight: Double,
    val horseWeight: Double,
)

/** 贡献分解行：某一批在茶量段与马匹段的归一化分量，供上层拆解分值来源。 */
data class ShareRow(
    val id: String,
    val teaNorm: Double,
    val horseNorm: Double,
    val teaShare: Double,
    val horseShare: Double,
)

/** 带名次条目：名次从 1 起，与得分一并陈列；名次只依排序结果，不另算分值。 */
data class BatchRankEntry(
    val rank: Int,
    val score: BatchScore,
)

/** 方案对照：两套方案各自居首批次与是否换位，供上层并列陈列口径差异。 */
data class SchemeComparison(
    val schemeA: WeightScheme,
    val schemeB: WeightScheme,
    val headA: String,
    val headB: String,
    val swapped: Boolean,
)
