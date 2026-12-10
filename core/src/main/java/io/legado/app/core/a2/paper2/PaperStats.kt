package io.legado.app.core.a2.paper2

/**
 * 纸纹链路只读统计快照。
 *
 * 为什么用不可变快照：计数在纤维生成与老化判定链路里持续累加，直接暴露
 * 可变字段会让上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param generateCalls 纤维生成次数
 * @param fibreCount 累计生成纤维条数
 * @param clipped 被裁剪线段条数
 * @param unknown 年份缺失次数
 * @param invalid 非法请求次数（密度/纸面非法、负年份）
 * @param averageAging 有效老化请求的平均老化度；无请求为 0，不除零
 */
data class PaperStats(
    val generateCalls: Long,
    val fibreCount: Long,
    val clipped: Long,
    val unknown: Long,
    val invalid: Long,
    val averageAging: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PaperStats = PaperStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：纤维结果与老化结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求平均老化度，纤维撒布归 [Fibre]、老化累积归 [Age]。
 */
class PaperStatsRecorder {

    private var generateCalls = 0L
    private var fibreCount = 0L
    private var clipped = 0L
    private var unknown = 0L
    private var invalid = 0L
    private var agingSum = 0.0
    private var agingCalls = 0L

    /** 上报一次纤维生成：条数与裁剪数入账；生成失败只计 invalid。 */
    fun recordFibre(result: FibreResult) {
        generateCalls++
        if (result.invalid) {
            invalid++
            return
        }
        fibreCount += result.segments.size.toLong()
        clipped += result.clipped.toLong()
    }

    /** 上报一次老化判定：unknown/invalid 分别计数，有效老化度进均值；unknown 与 invalid 都不进分母。 */
    fun recordAge(result: AgeResult) {
        if (result.unknown) unknown++
        if (result.invalid) invalid++
        if (!result.unknown && !result.invalid) {
            agingSum += result.aging
            agingCalls++
        }
    }

    /** 取当前计数只读快照；平均老化度按有效老化请求摊，无请求返 0 不除零。 */
    fun snapshot(): PaperStats {
        val avgAging = if (agingCalls == 0L) 0.0 else agingSum / agingCalls
        return PaperStats(
            generateCalls = generateCalls,
            fibreCount = fibreCount,
            clipped = clipped,
            unknown = unknown,
            invalid = invalid,
            averageAging = avgAging,
        )
    }
}
