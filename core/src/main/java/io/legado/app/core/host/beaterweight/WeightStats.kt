package io.legado.app.core.host.beaterweight

/**
 * 榜单条目：综合分、经纬贡献分解与占比，附带原始密度与名次百分位。
 *
 * 口径说明：
 * - [score] 综合分 = 经权重·经密 + 纬权重·纬密，分值越大排序越前。
 * - [warpContrib] / [weftContrib] 经纬各自的加权贡献（未归一）。
 * - [warpShare] / [weftShare] 贡献占比，两者之和为 1（综合分为 0 时记 0）。
 * - [warpDensity] / [weftDensity] 原始密度，便于回查条目底数。
 * - [warpDensityShare] 原始经密占比，识别经向型/纬向型规格。
 * - [rank] 名次从 1 开始，[rankPct] 名次占候选总数的百分位 0–1。
 */
data class WeightStats(
    val rank: Int,
    val id: String,
    val score: Double,
    val warpContrib: Double,
    val weftContrib: Double,
    val warpShare: Double,
    val weftShare: Double,
    val warpDensity: Double,
    val weftDensity: Double,
    val warpDensityShare: Double,
    val rankPct: Double,
    val densityCategory: String,
    val scoreBand: String
) {

    companion object {
        /** 综合分高档阈值：≥70 记高。 */
        const val HIGH_SCORE: Double = 70.0

        /** 综合分中档阈值：≥30 记中，其余记低。 */
        const val MID_SCORE: Double = 30.0

        /** 非法入参兜底：名次置 -1、标识置空串，数值全零，对象非空。 */
        fun invalid(): WeightStats = WeightStats(
            rank = -1,
            id = "",
            score = 0.0,
            warpContrib = 0.0,
            weftContrib = 0.0,
            warpShare = 0.0,
            weftShare = 0.0,
            warpDensity = 0.0,
            weftDensity = 0.0,
            warpDensityShare = 0.0,
            rankPct = 0.0,
            densityCategory = "",
            scoreBand = "低"
        )

        /** 按综合分定档位：高分挺括、中分可用、低分偏弱。 */
        fun bandOf(score: Double): String = when {
            score >= HIGH_SCORE -> "高"
            score >= MID_SCORE -> "中"
            else -> "低"
        }
    }

    /** 占比自检：经纬占比之和应在浮点误差内等于 1（零分条目除外）。 */
    fun sharesSumToOne(): Boolean {
        if (score <= 0.0) return warpShare == 0.0 && weftShare == 0.0
        val sum = warpShare + weftShare
        return kotlin.math.abs(sum - 1.0) <= 1.0E-9
    }

    /** 贡献自检：两条贡献之和应等于综合分。 */
    fun contribsMatchScore(): Boolean =
        kotlin.math.abs(warpContrib + weftContrib - score) <= 1.0E-9

    /** 密度自检：原始密度不得为负。 */
    fun densityNonNegative(): Boolean = warpDensity >= 0.0 && weftDensity >= 0.0

    /** 名次百分位自检：应在 0–1 之间。 */
    fun rankPctInRange(): Boolean = rankPct in 0.0..1.0

    /** 是否榜首：名次为 1。 */
    fun isTopRank(): Boolean = rank == 1
}
