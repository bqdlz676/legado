package io.legado.app.core.host.patinawearweight

// 双权重排序模型：按刻面面积与刻深两个维度给竹刻件打分排序。
// 模型只定义方案枚举、错误码、入参与结果信封；归一化与占比口径落在 Stats，排序落在 Host。

/** 两套权重方案。
 *  均衡：面积与刻深各占一半，用于整体品相横评；
 *  面积优先：面积七成、刻深三成，用于挑可刻幅面大的料。
 *  权重和恒为 1.0，保证得分可跨方案比较量级。 */
enum class WeightScheme(val label: String, val areaWeight: Double, val depthWeight: Double) {
    BALANCED("均衡", 0.5, 0.5),
    AREA_FIRST("面积优先", 0.7, 0.3);
}

/** 错误码口径：0 通过，1 批次为空，2 含非有限值，3 TopK 数量非正。 */
object WeightCode {
    const val OK = 0
    const val ERR_EMPTY_BATCH = 1
    const val ERR_ITEM_NON_FINITE = 2
    const val ERR_K_NON_POSITIVE = 3
}

/** 待排竹刻件：编号、刻面面积（平方毫米）、刻深（毫米）。
 *  编号用于并列时的稳定排序与结果回溯，模型不假定编号唯一。 */
data class WeightItem(val id: String, val area: Double, val depth: Double)

/** 逐条贡献分解：归一后的面积得分、刻深得分，以及各自占总分比例。
 *  占比之和为 1；总分全 0 时两项占比记 0，避免除零。 */
data class WeightContribution(
    val areaScore: Double,
    val depthScore: Double,
    val areaShare: Double,
    val depthShare: Double
)

/** 排序结果条目：编号、总分、名次、贡献分解。
 *  名次从 1 起；并列时按编号升序排列，保证同一批次结果可复现。 */
data class WeightRanked(
    val id: String,
    val score: Double,
    val rank: Int,
    val contribution: WeightContribution
)

/** 排序结果信封：code 判读口径，message 记录原因，scheme 记录所用方案，
 *  topK 为前 K 名，all 为全量排序；两列表恒非空，坏批次回落空列表。 */
data class WeightResult(
    val code: Int,
    val message: String,
    val scheme: WeightScheme,
    val topK: List<WeightRanked>,
    val all: List<WeightRanked>
)

/** 批次排序汇总：通过/退回件数、平均分、头名编号与两维均值。
 *  为什么单独建模：复盘要同时看总分分布与面积/刻深均值，
 *  散落在 Host 局部变量里无法序列化回写。 */
data class WeightBatchSummary(
    val total: Int,
    val accepted: Int,
    val rejected: Int,
    val averageScore: Double,
    val topId: String,
    val averageArea: Double,
    val averageDepth: Double,
    val scheme: WeightScheme
)
