package io.legado.app.core.a2.candle2

/**
 * 烛影批次画像只读快照。
 *
 * @param sampleCount 采样事件总数（抖动与投影两路合计，作分母对账）
 * @param steadyCount 恒定光次数
 * @param clampedCount 抖动幅度越界钳制次数
 * @param offscreenCount 投影出画布裁剪次数
 * @param invalidCount 非法件条数（投影路）
 * @param averageJitter 平均亮度抖动幅度；空集记 0 不除零
 * @param averageShadowLength 合法投影件平均长度；无合法件记 0
 */
data class CandleStats(
    val sampleCount: Int,
    val steadyCount: Int,
    val clampedCount: Int,
    val offscreenCount: Int,
    val invalidCount: Int,
    val averageJitter: Double,
    val averageShadowLength: Double,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: CandleStats = CandleStats(0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 烛影画像装配器：抖动结果与投影结果各取一口径，拼成一张对账快照。
 *
 * 本层不重判摇曳与出界，只做归拢与均值换算；同一标记不在两层各算一遍，避免口径漂移。
 */
object CandleStatsBuilder {

    /**
     * 由抖动清单 [flickers] 与投影清单 [shadows] 生成画像。
     *
     * 平均投影长度分母只取合法投影件；抖动幅度按采样件摊算；空集或全非法时记 0，不除零。
     */
    fun build(flickers: List<FlickerResult>, shadows: List<ShadowResult>): CandleStats {
        val averageJitter = if (flickers.isEmpty()) {
            0.0
        } else {
            flickers.map { it.amplitude }.average()
        }
        val validShadows = shadows.filter { !it.invalid }
        val averageLength = if (validShadows.isEmpty()) {
            0.0
        } else {
            validShadows.map { it.length }.average()
        }
        return CandleStats(
            sampleCount = flickers.size + shadows.size,
            steadyCount = flickers.count { it.steady },
            clampedCount = flickers.count { it.clamped },
            offscreenCount = shadows.count { it.offscreen },
            invalidCount = shadows.count { it.invalid },
            averageJitter = averageJitter,
            averageShadowLength = averageLength,
        )
    }
}
