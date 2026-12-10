package io.legado.app.core.host.rudderweight

/**
 * 船位排序注记模型：一条参评船的推进力与稳度余量原始量，以及加权后的得分分解。
 * 适用条件：推进力与稳度余量量纲不同，先在同批内做 min-max 归一化再加权，
 * 不归一化则两维不可比；非法数值在归一化入口处兜底为 0，不抛异常。
 */
data class RudderWeightBoat(
    val id: String,
    val thrust: Double,
    val stability: Double
)

/**
 * 单条得分分解：归一化后的两维分值、两段贡献占比、总分与名次。
 * 推进段占比 = 推进加权项 / 总分；稳度段占比 = 稳度加权项 / 总分，两段相加为 1。
 * 名次从 1 起；未进入排名的条目名次记 0。
 */
data class RudderWeightScore(
    val rank: Int,
    val boat: RudderWeightBoat,
    val normalizedThrust: Double,
    val normalizedStability: Double,
    val thrustSegmentShare: Double,
    val stabilitySegmentShare: Double,
    val totalScore: Double,
    val scheme: String
) {
    /** 推进段是否主导：推进占比过半即认为该船名次主要靠推力拉动。 */
    val isThrustHeavy: Boolean
        get() = thrustSegmentShare > 0.5
}

/** 权重方案定义：两套可切；权重之和恒为 1，保证总分仍在归一化量纲内。 */
enum class RudderWeightScheme(
    val code: String,
    val label: String,
    val thrustWeight: Double,
    val stabilityWeight: Double
) {
    // 均衡方案：推进与稳度各占一半，适合两维同等看重的常规排序。
    BALANCED("balanced", "均衡", 0.5, 0.5),
    // 推进优先方案：推进占七成、稳度占三成，适合竞速类只看航速潜力的排序。
    THRUST_FIRST("thrust_first", "推进优先", 0.7, 0.3);

    companion object {
        /** 按 code 取方案；未知 code 回退均衡，保证调用方传错也有确定结果。 */
        fun fromCode(code: String): RudderWeightScheme {
            return values().firstOrNull { it.code == code } ?: BALANCED
        }
    }
}
