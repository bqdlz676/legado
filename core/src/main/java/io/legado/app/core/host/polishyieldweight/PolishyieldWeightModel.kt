package io.legado.app.core.host.polishyieldweight

/**
 * 双权重排序模型：按出米率与碎米率对批次打分排序，输出 TopK 与逐条贡献分解。
 * 出米率越高越优，碎米率越低越优；两套权重方案可切换，分数口径在本包内自洽，不接外部数据源。
 */

// 比率合法区间（百分数）：出米率、碎米率都落在 0–100，越界即判非法，不做静默裁剪。
internal const val RATE_MIN: Double = 0.0
internal const val RATE_MAX: Double = 100.0

// 分数档位阈值：总分 30 以上优，20–30 良，10–20 中，10 以下差；阈值随两套方案共用。
internal const val BAND_EXCELLENT_MIN: Double = 30.0
internal const val BAND_GOOD_MIN: Double = 20.0
internal const val BAND_FAIR_MIN: Double = 10.0

/** 待排批次：id 用于并列时的确定性次序，出米率与碎米率均取百分数。 */
data class PolishyieldBatch(
    val id: String,
    val yieldRate: Double,
    val brokenRate: Double
)

/**
 * 权重方案：均衡版出米权重略高；碎米优先版加重碎米扣分，把高碎米批次压到后面。
 * 权重只在包内折算分数用，不与其他包的评分口径混用。
 */
enum class PolishyieldScheme(val label: String, val yieldWeight: Double, val brokenWeight: Double) {
    BALANCED("均衡", 0.6, 0.4),
    BROKEN_FIRST("碎米优先", 0.4, 0.6)
}

/** 分数档位：按总分落优/良/中/差，仅作展示分层，不参与排序。 */
enum class PolishyieldBand(val label: String) {
    EXCELLENT("优"),
    GOOD("良"),
    FAIR("中"),
    POOR("差")
}

/**
 * 单条评分：yieldPart 为出米段得分，brokenPart 为碎米段扣分；
 * yieldShare/brokenShare 为两段在总分绝对值中的贡献占比，便于复盘名次由哪一段拉开。
 */
data class PolishyieldScore(
    val id: String,
    val yieldRate: Double,
    val brokenRate: Double,
    val yieldPart: Double,
    val brokenPart: Double,
    val score: Double,
    val yieldShare: Double,
    val brokenShare: Double,
    val rank: Int,
    val bandLabel: String
)

/** 错误码：NaN、出米率越界、碎米率越界、TopK 越界各占一位；空列表走 Empty 态不算错。 */
enum class PolishyieldWeightErr(val code: Int, val label: String) {
    OK(0, "正常"),
    ERR_NAN(1, "含非数值"),
    ERR_YIELD(2, "出米率越界"),
    ERR_BROKEN(3, "碎米率越界"),
    ERR_TOPK(4, "TopK 越界")
}

/** 排序结果：topK 为截断后的前列批次，ranked 为全量带名次评分；bestId/worstId 记首尾批次。 */
data class PolishyieldWeightOutcome(
    val errCode: Int,
    val errLabel: String,
    val schemeLabel: String,
    val bestId: String,
    val worstId: String,
    val avgScore: Double,
    val avgYield: Double,
    val avgBroken: Double,
    val topK: List<PolishyieldScore>,
    val ranked: List<PolishyieldScore>
)

/** 宿主状态四态：Ready 全量排出；Degraded 被 TopK 截断；Empty 无批次；Failed 非法入参。 */
sealed interface PolishyieldWeightState {
    data class Ready(val outcome: PolishyieldWeightOutcome) : PolishyieldWeightState
    data class Degraded(val outcome: PolishyieldWeightOutcome) : PolishyieldWeightState
    data object Empty : PolishyieldWeightState
    data class Failed(val errCode: Int, val errLabel: String) : PolishyieldWeightState
}

/** 宿主动作：按指定方案与 K 值排序，或复位累计。 */
sealed interface PolishyieldWeightHostAction {
    data class Rank(
        val batches: List<PolishyieldBatch>,
        val scheme: PolishyieldScheme,
        val topK: Int
    ) : PolishyieldWeightHostAction

    data object Reset : PolishyieldWeightHostAction
}
