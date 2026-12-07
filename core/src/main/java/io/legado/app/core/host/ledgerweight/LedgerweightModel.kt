package io.legado.app.core.host.ledgerweight

/**
 * 双权重排序模型：只承载仓号记录、权重口径、分层标签与排序条目，不含打分行为。
 * 为什么权重方案做成枚举：两套权重可切换，方案名随结果带出，便于复核用的是哪一套。
 * 适用条件：周转次数为非负实数，损耗率为 0 到 1 之间的小数。
 */

/** 权重方案：周转主导偏好用频，损耗主导优先压亏。 */
enum class WeightScheme {
    TURNOVER_FIRST, // 周转次数权重高，损耗惩罚权重低
    LOSS_FIRST // 损耗惩罚权重高，周转贡献权重低
}

/** 排序分层：A 优、B 中、C 弱，按名次三段切分，便于分级处置。 */
enum class WeightTier {
    A, // 前三分之一
    B, // 中间三分之一
    C // 后三分之一
}

/** 排序错误码：空批次、非有限值、损耗率越界分别成码，不抛异常。 */
enum class WeightErrorCode {
    OK,
    EMPTY, // 没有仓号记录，无从排序
    NOT_FINITE, // 出现 NaN 或无穷大
    BAD_LOSS // 损耗率不在 [0,1] 区间
}

/** 权重画像：方案对应的周转权重、损耗惩罚权重与说明，集中维护便于对账。 */
data class WeightProfile(
    val scheme: WeightScheme,
    val turnWeight: Double,
    val lossWeight: Double,
    val label: String
)

/** 权重目录：两套方案的权重系数在此单点定义，Host 与测试共用。 */
object WeightCatalog {

    /** 周转主导：0.7 看频次，0.3 罚损耗。 */
    const val TURN_FIRST_TURN = 0.7

    /** 周转主导的损耗惩罚权重。 */
    const val TURN_FIRST_LOSS = 0.3

    /** 损耗主导：0.3 看频次，0.7 罚损耗。 */
    const val LOSS_FIRST_TURN = 0.3

    /** 损耗主导的损耗惩罚权重。 */
    const val LOSS_FIRST_LOSS = 0.7

    /** TopK 下限：切片条数小于一时按下限一名处理。 */
    const val MIN_TOP_K = 1

    /** 按方案取权重画像。 */
    fun profileOf(scheme: WeightScheme): WeightProfile {
        return when (scheme) {
            WeightScheme.TURNOVER_FIRST -> WeightProfile(
                scheme, TURN_FIRST_TURN, TURN_FIRST_LOSS, "周转主导"
            )
            WeightScheme.LOSS_FIRST -> WeightProfile(
                scheme, LOSS_FIRST_TURN, LOSS_FIRST_LOSS, "损耗主导"
            )
        }
    }
}

/** 单仓记录：仓号、周期内周转次数、损耗率。 */
data class WeightRecord(
    val granaryId: String,
    val turnover: Double,
    val lossRate: Double
)

/**
 * 排序条目：最终得分、两项贡献分解、归一化原值与分层标签同时保留。
 * 为什么保留分解值：只给总分看不出是周转拉起来的还是损耗压下去的，
 * 对账与调权时需要拆开看。
 */
data class WeightEntry(
    val granaryId: String,
    val rank: Int,
    val rawScore: Double,
    val turnoverContrib: Double,
    val lossPenalty: Double,
    val normalizedTurnover: Double,
    val normalizedLoss: Double,
    val contribShare: Double,
    val tier: WeightTier
)

/** 排序结果：方案、全量条目、TopK 切片与错误码。 */
data class WeightResult(
    val scheme: WeightScheme,
    val entries: List<WeightEntry>,
    val topK: List<WeightEntry>,
    val recordCount: Int,
    val errorCode: WeightErrorCode
)

/**
 * 单条诊断：记录是否可用与不可用原因清单。
 * 为什么原因用清单而不是单码：一条记录可能同时缺周转、损耗越界、仓号空白，
 * 逐条列清便于修数，而不是改对一项又冒出下一项。
 */
data class WeightDiagnosis(
    val granaryId: String,
    val valid: Boolean,
    val reasons: List<String>
)
