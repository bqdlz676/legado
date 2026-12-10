package io.legado.app.core.a2.rubbing2

/**
 * 拓片批次画像只读快照。
 *
 * 为什么用不可变快照：拓印事件在使用链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param impressionCount 拓印事件总数（含非法件，作分母对账）
 * @param overInkedCount 过墨次数
 * @param erodedCount 字口崩缺超限次数
 * @param clampedCount 石花阈值越界钳制次数
 * @param invalidCount 非法件条数（墨色路）
 * @param averageLightness 合法墨色件平均明度；无合法件记 0 不除零
 * @param averageEdgeIntegrity 平均字口完整度 = 1 − 崩缺比；空集记 0
 */
data class RubbingStats(
    val impressionCount: Int,
    val overInkedCount: Int,
    val erodedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val averageLightness: Double,
    val averageEdgeIntegrity: Double,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: RubbingStats = RubbingStats(0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 拓片画像装配器：墨色结果与石面结果各取一口径，拼成一张对账快照。
 *
 * 本层不重判过墨与崩缺，只做归拢与均值换算；同一标记不在两层各算一遍，避免口径漂移。
 */
object RubbingStatsBuilder {

    /**
     * 由墨色清单 [inks] 与石面清单 [stones] 生成画像。
     *
     * 明度均值分母只取合法墨色件；完整度按石面件摊算；空集或全非法时记 0，不做除零。
     */
    fun build(inks: List<InkResult>, stones: List<StoneResult>): RubbingStats {
        val validInks = inks.filter { !it.invalid }
        val averageLightness = if (validInks.isEmpty()) {
            0.0
        } else {
            validInks.map { it.lightness }.average()
        }
        val integrity = stones.map { 1.0 - it.erosionRatio }
        val averageIntegrity = if (integrity.isEmpty()) 0.0 else integrity.average()
        return RubbingStats(
            impressionCount = inks.size,
            overInkedCount = inks.count { it.overInked },
            erodedCount = stones.count { it.eroded },
            clampedCount = stones.count { it.clamped },
            invalidCount = inks.count { it.invalid },
            averageLightness = averageLightness,
            averageEdgeIntegrity = averageIntegrity,
        )
    }
}
