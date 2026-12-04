package io.legado.app.core.a2.seal2

/**
 * 印章批次画像只读快照。
 *
 * 为什么用不可变快照：落印事件在使用链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param stampCount 落印事件总数（含非法件，用于分母对账）
 * @param brokenCount 残缺超阈值提示重盖次数
 * @param wornCount 磨损度超阈值次数
 * @param invalidCount 非法件条数（落印与磨损两路合计）
 * @param averagePressure 平均压感（只取合法落印件）；无合法件记 0，不除零
 * @param averageWearLevel 平均磨损度（只取合法磨损件）；无合法件记 0，不除零
 */
data class SealStats(
    val stampCount: Int,
    val brokenCount: Int,
    val wornCount: Int,
    val invalidCount: Int,
    val averagePressure: Double,
    val averageWearLevel: Double,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: SealStats = SealStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 印章画像装配器：落印结果与磨损结果各取一口径，拼成一张对账快照。
 *
 * 本层不重判残缺与磨损，只做归拢与均值换算；同一标记不在两层各算一遍，避免口径漂移。
 */
object SealStatsBuilder {

    /**
     * 由落印清单 [stamps] 与磨损清单 [wears] 生成画像。
     *
     * 两路均值分母都只取合法件；空集或全非法时记 0，不做除零。
     */
    fun build(stamps: List<StampResult>, wears: List<WearResult>): SealStats {
        val validPressures = stamps.filter { !it.invalid }.map { it.pressure }
        val validWears = wears.filter { !it.invalid }.map { it.wearLevel }
        val averagePressure = if (validPressures.isEmpty()) 0.0 else validPressures.average()
        val averageWearLevel = if (validWears.isEmpty()) 0.0 else validWears.average()
        return SealStats(
            stampCount = stamps.size,
            brokenCount = stamps.count { it.broken },
            wornCount = wears.count { it.worn },
            invalidCount = stamps.count { it.invalid } + wears.count { it.invalid },
            averagePressure = averagePressure,
            averageWearLevel = averageWearLevel,
        )
    }
}
