package io.legado.app.core.host.chaffgateweight

// 双权重排序模块：按净谷率与耗力两项指标给车次排序，输出 TopK 与逐条贡献分解；
// 两套权重方案（均衡 / 净谷优先）可切换。本模块只做车次工艺排序注记，不接仓场收粮模块。

// 权重方案：grainWeight 为净谷段权重，effortWeight 为耗力段权重；两段权重同方案内归一到 1
enum class WeightScheme(val label: String, val grainWeight: Double, val effortWeight: Double) {
    BALANCED("均衡", 0.5, 0.5),
    PRIORITY_GRAIN("净谷优先", 0.7, 0.3),
}

// 车次输入：id 车次编号；grainRate 净谷率（0–1，越高越好）；effort 耗力（非负，越低越好）
data class TripItem(
    val id: String,
    val grainRate: Double,
    val effort: Double,
)

// 逐条得分分解：grainScore 为净谷段得分（0–1）；effortScore 为耗力段得分（0–1，耗力越低分越高）；
// grainShare / effortShare 为两段对合计分的贡献占比；totalScore 为加权合计；rank 为名次（1 起）；
// valid=false 表示该车次入参无效，未参与排序
data class TripScore(
    val itemId: String,
    val grainScore: Double,
    val effortScore: Double,
    val grainShare: Double,
    val effortShare: Double,
    val totalScore: Double,
    val rank: Int,
    val valid: Boolean,
)

// 方案注记：把当前方案的名称与两段权重打包，便于上层陈列所用口径，权重不在宿主外另造
data class SchemeMeta(
    val schemeLabel: String,
    val grainWeight: Double,
    val effortWeight: Double,
)

// 名次摘要：只留排名、合计分与两段占比，供 TopK 列表轻量取用；完整分解留在 TripScore 里
data class ScoreSummary(
    val itemId: String,
    val rank: Int,
    val totalScore: Double,
    val grainShare: Double,
    val effortShare: Double,
)

// 排序请求：items 为待排车次；scheme 为权重方案；topK 为留存前若干名
data class WeightSpec(
    val items: List<TripItem>,
    val scheme: WeightScheme,
    val topK: Int,
)

// 排序错误码：OK 为有有效车次；EMPTY_LIST 为空表；无效车次不计入错误码，单列 invalidCount
enum class WeightError(val label: String) {
    OK("可排序"),
    EMPTY_LIST("车次为空"),
}

// 排序报告：topK 为前列名次；allScores 为全量分解（含无效车次占位）；count 为入参车次总数
data class WeightReport(
    val scheme: WeightScheme,
    val topK: List<TripScore>,
    val allScores: List<TripScore>,
    val count: Int,
    val validCount: Int,
    val invalidCount: Int,
    val error: WeightError,
) {
    val valid: Boolean get() = error == WeightError.OK
}

// 宿主动作：Rank 提交一次排序；Reset 清空累计计数
sealed class ChaffgateweightAction {
    data class Rank(val spec: WeightSpec) : ChaffgateweightAction()
    data object Reset : ChaffgateweightAction()
}
