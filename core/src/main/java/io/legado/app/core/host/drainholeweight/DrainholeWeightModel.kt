package io.legado.app.core.host.drainholeweight

/**
 * 双权重排序模型（drainholeweight）。
 * 盆品按盆腔容积与透气孔面积两个维度加权打分，输出名次与逐条贡献分解。
 */

/** 待评盆品：标识 id、盆腔容积 volume、透气孔面积 holeArea。 */
data class DrainholeWeightItem(
    val id: String,
    val volume: Double,
    val holeArea: Double
)

/**
 * 两套可切权重方案。
 * BALANCED 两项各半，兼顾能装与透气；VOLUME_FIRST 加重容积、压低透气，
 * 选型偏大容量时使用。权重之和恒为 1，便于两段占比直接对照。
 */
enum class WeightScheme(val volumeWeight: Double, val ventWeight: Double) {
    BALANCED(0.5, 0.5),
    VOLUME_FIRST(0.7, 0.3)
}

/** 相邻名次分差：上一名与下一名的总分差，拉开档次用。 */
data class RankGap(
    val upperId: String,
    val lowerId: String,
    val gap: Double
)

/** 两套方案对照结论：各自头名、头名是否一致、头名领先第二名的幅度。 */
data class SchemeComparison(
    val balancedTop1: String,
    val volumeFirstTop1: String,
    val top1Stable: Boolean,
    val leadMargin: Double
)

/** 分数段标签：按总分归入三档，供选型分层。 */
enum class ScoreBand {
    TOP,     // 高分段
    MIDDLE,  // 中分段
    LOW      // 低分段
}

/**
 * 单条评分行。
 * normVolume / normVent 为批内归一化值；volShare / ventShare 为两段贡献占比，
 * 二者在 score 大于 0 时合计为 1，便于看每条盆品靠哪一段拿分。
 */
data class DrainholeScoreRow(
    val id: String,
    val score: Double,
    val normVolume: Double,
    val normVent: Double,
    val volShare: Double,
    val ventShare: Double,
    val scheme: WeightScheme
)
