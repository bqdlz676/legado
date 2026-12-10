package io.legado.app.core.host.nebulaweight

/**
 * 原始事件。
 * 为什么持续时间与峰值亮度分字段：排序是双权重合成，分解展示时要能各自还原，
 * 合并成一个分数会丢掉贡献来源，事后无法回查。
 */
data class NebulaEventRaw(
    val id: String,
    val durationSec: Double,
    val peak: Double
)

/**
 * 两套权重方案。
 * 为什么权重和固定为一：总分是归一化标度上的凸组合，权重和为一才能保证总分仍落在 [0,1]；
 * 时长优先偏持久可见，峰值优先偏瞬时醒目，两套可切换对比。
 */
enum class NebulaScheme(
    val durationWeight: Double,
    val peakWeight: Double,
    val label: String
) {
    DURATION_FIRST(0.7, 0.3, "时长优先"),
    PEAK_FIRST(0.3, 0.7, "峰值优先")
}

/**
 * 排序后事件。
 * durationScore / peakScore 为加权后的分项贡献，totalScore 为二者之和；
 * rank 从 1 起，便于直接展示名次。
 */
data class NebulaRankedEvent(
    val id: String,
    val durationSec: Double,
    val peak: Double,
    val durationScore: Double,
    val peakScore: Double,
    val totalScore: Double,
    val rank: Int
)

/** 宿主对外状态：成功为 Ranked，无可用输入为 Empty；非法入参在 Ranked 里带错误码。 */
sealed class NebulaWeightState {
    data class Ranked(
        val events: List<NebulaRankedEvent>,
        val scheme: NebulaScheme,
        val topK: Int,
        val errorCode: Int,
        val message: String
    ) : NebulaWeightState()

    data object Empty : NebulaWeightState()
}

/** 宿主动作：承载待排事件、权重方案与 TopK 条数。 */
sealed class NebulaWeightAction {
    data class Rank(
        val events: List<NebulaEventRaw>,
        val scheme: NebulaScheme,
        val topK: Int
    ) : NebulaWeightAction()
}

/** 错误码：空列表 / 负值非法 / 非有限值，三类分开便于测试逐码断言。 */
object NebulaWeightErrors {
    const val OK = 0
    const val EMPTY = 1
    const val ILLEGAL_VALUE = 2
    const val NON_FINITE = 3
}

/**
 * 两方案名次对照。
 * rankDelta 为峰值优先名次减时长优先名次：正值表示峰值方案下名次下滑，
 * 用于识别换权后名次翻转的事件，避免只看单方案排序。
 */
data class NebulaSchemeFlip(
    val id: String,
    val rankDurationFirst: Int,
    val rankPeakFirst: Int,
    val rankDelta: Int
)

/**
 * 批次成绩区间。
 * topGap 为头名与次名总分之差，断层越大说明榜首优势越稳固；事件数为参与排序的批内条数。
 */
data class NebulaScoreRange(
    val maxScore: Double,
    val minScore: Double,
    val topGap: Double,
    val eventCount: Int
)

/**
 * 事件贡献摘要。
 * durationRatio / peakRatio 为分项占总分的比例，二者之和为一；
 * 总分为零的平权事件两项占比记零，避免除零发散。
 */
data class NebulaEventSummary(
    val id: String,
    val durationRatio: Double,
    val peakRatio: Double,
    val totalScore: Double
)
