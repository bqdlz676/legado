package io.legado.app.core.host.powderfineweight

// 本包只做药碾批次排序注记：细度合格率与工时双权重打分，不触达医方与药圃数据包。

/** 待排序批次：qualifiedRate 为细度合格率（0–1），workMinutes 为本批碾制工时（分钟）。 */
data class WeightBatch(
    val batchId: String,
    val qualifiedRate: Double,
    val workMinutes: Double
)

/**
 * 两套可切换权重方案。
 * BALANCED：细度与工时各半，用于日常台账横向比较；
 * FINE_PRIORITY：细度占七成，用于赶细粉订单时优先保质量。
 * 权重和均为 1，打分口径在同一方案内可横向加总。
 */
enum class WeightScheme(val qualWeight: Double, val timeWeight: Double) {
    BALANCED(0.5, 0.5),
    FINE_PRIORITY(0.7, 0.3)
}

/**
 * 综合分档位：按总分四段分级，供台账快速圈出优先复碾批次。
 * 分界值写死在 Host.tierOf 内并注明理由，档位不参与打分，只做展示分层。
 */
enum class RankTier {
    A,  // 优等：综合分 0.80 及以上
    B,  // 良好：0.60–0.80
    C,  // 待改进：0.40–0.60
    D   // 落后：0.40 以下
}

/**
 * 打分结果：score 为综合分；qualContrib/timeContrib 为两段加权贡献绝对值，
 * qualShare/timeShare 为两段贡献占总分的比例（0–1），rank 为 1 起始名次。
 */
data class ScoredBatch(
    val batchId: String,
    val score: Double,
    val qualContrib: Double,
    val timeContrib: Double,
    val qualShare: Double,
    val timeShare: Double,
    val rank: Int
)

/** 排序结果：allRanked 为全量名次表，topK 为前 K 名切片；scheme 回写所用方案。 */
data class RankResult(
    val scheme: WeightScheme,
    val topK: List<ScoredBatch>,
    val allRanked: List<ScoredBatch>
)

/** 档位分界常量集中登记，调整分层口径只动这一处。 */
internal object WeightTierBounds {
    const val TIER_A_MIN = 0.80
    const val TIER_B_MIN = 0.60
    const val TIER_C_MIN = 0.40
}
