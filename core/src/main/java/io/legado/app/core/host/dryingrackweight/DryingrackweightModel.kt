package io.legado.app.core.host.dryingrackweight

// 双权重批次排序：按株数与含水率两套权重给批次打分，输出 TopK 与逐条贡献分解。
// 本包只做采制批次的排产排序，不作任何医学建议；空批次与非法批次回落确定对象，不抛异常。

/** 含水率合法区间（百分数）：排序与校验都以此为界。 */
const val MOISTURE_LOW = 0.0
const val MOISTURE_HIGH = 100.0

/** 非法批次错误码：0 成功，其余标明被拒原因，便于统计哪一类录入问题最多。 */
object WeightErr {
    const val OK = 0
    const val ERR_BLANK_ID = 1
    const val ERR_NEGATIVE_COUNT = 2
    const val ERR_NAN_MOISTURE = 3
    const val ERR_MOISTURE_RANGE = 4
}

/**
 * 权重方案：均衡方案株数/含水率各半；含水优先方案倾斜含水率。
 * 两套权重可切换，权重值写死在枚举里，避免调用方临时传错配比。
 */
enum class WeightScheme(
    val code: Int,
    val label: String,
    val countWeight: Double,
    val moistWeight: Double,
) {
    BALANCED(0, "均衡", 0.5, 0.5),
    MOISTURE_FIRST(1, "含水优先", 0.3, 0.7),
}

/** 待排批次：id 为批次标记，plantCount 为株数，moisture 为含水率百分数。 */
data class WeightBatch(
    val id: String,
    val plantCount: Long,
    val moisture: Double,
)

/**
 * 单条排序结果：含归一化分量、两段贡献值与段内占比。
 * countSegmentRatio / moistSegmentRatio 描述得分来自株数段与含水段的相对比重。
 */
data class WeightRankedItem(
    val id: String,
    val rank: Int,
    val score: Double,
    val countNorm: Double,
    val moistNorm: Double,
    val countShare: Double,
    val moistShare: Double,
    val countSegmentRatio: Double,
    val moistSegmentRatio: Double,
)

/** 非法问题记录：batchId 标明批次，code 对齐失败类别，detail 为人读说明。 */
data class WeightIssue(
    val batchId: String,
    val code: Int,
    val detail: String,
)

/** 方案权重快照：把两套权重从枚举里拆成纯数据，便于统计与展示复用。 */
data class SchemeWeights(
    val countWeight: Double,
    val moistWeight: Double,
)

/** 排序状态：非法批次不参与打分，单列 invalidIds；TopK 与全量排名同时给出。
 * ok 为 false 表示没有可排序的合法批次，此时各列表为空、数值为确定零值。
 */
data class WeightRankState(
    val ok: Boolean,
    val schemeCode: Int,
    val schemeLabel: String,
    val totalBatches: Int,
    val validCount: Int,
    val invalidCount: Int,
    val invalidIds: List<String>,
    val topK: Int,
    val ranked: List<WeightRankedItem>,
    val topItems: List<WeightRankedItem>,
) {
    companion object {
        /** 空态工厂：所有列表为空、计数为零，方案信息保留入参。 */
        fun empty(scheme: WeightScheme, total: Int, invalidIds: List<String>, topK: Int): WeightRankState =
            WeightRankState(
                ok = false,
                schemeCode = scheme.code,
                schemeLabel = scheme.label,
                totalBatches = total,
                validCount = 0,
                invalidCount = invalidIds.size,
                invalidIds = invalidIds,
                topK = topK,
                ranked = emptyList(),
                topItems = emptyList(),
            )
    }
}

/** 宿主动作 sealed：上层把排序意图封装成动作，宿主只消费动作并回状态。 */
sealed class WeightAction {
    /** 按指定方案与 TopK 排序一批批次。 */
    data class Rank(
        val batches: List<WeightBatch>,
        val scheme: WeightScheme,
        val topK: Int,
    ) : WeightAction()

    /** 重置到空态：无参 data object，不带括号。 */
    data object Reset : WeightAction()
}
