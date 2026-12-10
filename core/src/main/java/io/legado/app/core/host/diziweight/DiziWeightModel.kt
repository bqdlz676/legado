package io.legado.app.core.host.diziweight

/**
 * 笛音主音排序模型：按弦序与音强双权重算主音次序。
 * 口径约束：纯数值加权，不引音频库；两套权重可切，贡献分解逐项可查。
 */

/**
 * 权重方案：
 * ORDER_FIRST 只看弦序（越靠前权重越高）；
 * LOUDNESS_FIRST 只看音强；
 * BLENDED 两套各半混合。切换方案不改候选数据，只改加权口径。
 */
enum class WeightScheme(val label: String) {
    ORDER_FIRST("order"),
    LOUDNESS_FIRST("loudness"),
    BLENDED("blended")
}

/**
 * 一个待排序候选音：index 为候选编号，order 为弦序（1 起，越小越主），
 * loudness 为音强（非负实数，0 表示极弱）。
 */
data class VoiceCandidate(
    val index: Int,
    val order: Int,
    val loudness: Double
)

/**
 * 排序后的候选：score 为总分，orderWeight/loudnessWeight 为归一后的两套分量，
 * orderShare/loudnessShare 为该分量在总分中的占比（贡献分解）。
 * 单方案时另一套分量为 0，占比相应为 0，不留 null。
 */
data class WeightedVoice(
    val index: Int,
    val order: Int,
    val score: Double,
    val orderWeight: Double,
    val loudnessWeight: Double,
    val orderShare: Double,
    val loudnessShare: Double
)

/**
 * 排序结果：voices 为全量排序，topK 为前 K 名。
 * ok=false 时列表给空表，errorCode 标明原因，不抛异常。
 */
data class WeightResult(
    val ok: Boolean,
    val errorCode: Int,
    val scheme: String,
    val voices: List<WeightedVoice>,
    val topK: List<WeightedVoice>
)

/**
 * 排序汇总：候选数、已排序数、TopK 条数、最高分、平均分。
 * 平均分只在已排序样本上取，错误分支不参与统计。
 */
data class WeightStats(
    val candidateCount: Int,
    val rankedCount: Int,
    val topKSize: Int,
    val maxScore: Double,
    val meanScore: Double
)
