package io.legado.app.core.a2.silk2

/**
 * 绢帛批次画像只读快照。
 *
 * 为什么用不可变快照：计数在生成链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param generationCount 织纹生成条目总数（含非法件，用于分母对账）
 * @param skewedCount 两向密度偏离等密带条数
 * @param overlapCount 折叠超 180° 条数
 * @param invalidCount 非法件条数（织纹与褶皱两路合计）
 * @param averagePitch 合法件平均节距；无合法件记 0，不除零
 * @param foldCount 褶皱条数
 */
data class SilkStats(
    val generationCount: Int,
    val skewedCount: Int,
    val overlapCount: Int,
    val invalidCount: Int,
    val averagePitch: Double,
    val foldCount: Int,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: SilkStats = SilkStats(0, 0, 0, 0, 0.0, 0)
    }
}

/**
 * 绢帛画像装配器：织纹结果与褶皱结果各取一口径，拼成一张对账快照。
 *
 * 本层不重判疏密与折叠，只做归拢与均值换算；同一标记不在两层各算一遍，避免口径漂移。
 */
object SilkStatsBuilder {

    /**
     * 由织纹清单 [weaves] 与褶皱清单 [folds] 生成画像。
     *
     * 平均节距分母只取合法织纹件；空集或全非法时记 0，不做除零。
     */
    fun build(weaves: List<WeaveResult>, folds: List<FoldResult>): SilkStats {
        val validPitches = weaves.filter { !it.invalid }.map { it.pitch }
        val averagePitch = if (validPitches.isEmpty()) 0.0 else validPitches.average()
        return SilkStats(
            generationCount = weaves.size,
            skewedCount = weaves.count { it.skewed },
            overlapCount = folds.count { it.overlap },
            invalidCount = weaves.count { it.invalid } + folds.count { it.invalid },
            averagePitch = averagePitch,
            foldCount = folds.size,
        )
    }
}
