package io.legado.app.core.a2.campaign2

import kotlin.math.max

/**
 * 路线摘要：进度、预计剩余日程与是否按节奏推进。
 *
 * @param progress 累计推进占目标里程比例（0..1）
 * @param arrived 是否已抵达
 * @param activeDays 实际推进过的天数
 * @param etaDays 按当前日均里程估算的剩余日程（天）
 * @param maxDaily 单日最大推进里程
 * @param onTrack 实际推进是否达到计划里程的半数底线
 * @param verdict 摘要三态，回源 [MarchReport.verdict]
 */
data class RouteDigest(
    val progress: Double,
    val arrived: Boolean,
    val activeDays: Int,
    val etaDays: Int,
    val maxDaily: Double,
    val onTrack: Boolean,
    val verdict: Campaign2Verdict,
) {

    /** 剩余进度：目标里程未完成比例，不为负；已到达为 0。 */
    val remainingFraction: Double
        get() = (1.0 - progress).coerceAtLeast(0.0)

    /** 活跃日日均推进进度；无活跃日为 0，不除零。 */
    val pacePerActiveDay: Double
        get() = if (activeDays == 0) 0.0 else progress.coerceAtMost(1.0) / activeDays
}

/**
 * 摘要装配器：从 [MarchReport] 折算进度与 ETA，不重算行军规则。
 *
 * 为什么摘要与推进分件：推进件负责逐日状态转移，摘要件只做只读折算；两件解耦后，
 * 调整扣粮或到达口径不会牵动进度与 ETA 的展示口径。
 */
object RouteDigestBuilder {

    /** 节奏底线：实际推进不足计划里程的半数视为掉队。 */
    private const val ON_TRACK_RATIO = 0.5

    /**
     * 由行军报告 [report] 出摘要；非法报告回退空摘要并标 invalid。
     */
    fun digest(report: MarchReport): RouteDigest {
        if (report.verdict == Campaign2Verdict.Invalid) {
            return RouteDigest(
                progress = 0.0,
                arrived = false,
                activeDays = 0,
                etaDays = 0,
                maxDaily = 0.0,
                onTrack = false,
                verdict = Campaign2Verdict.Invalid,
            )
        }

        val target = max(report.targetDistance, 0.0)
        val progress = if (target <= 0.0) 1.0 else report.totalTraveled / target
        val activeDays = report.days.count { !it.halted }
        val avgDaily = if (activeDays == 0) 0.0 else report.totalTraveled / activeDays
        val remaining = max(target - report.totalTraveled, 0.0)
        val eta = if (avgDaily <= 0.0 || remaining <= 0.0) {
            0
        } else {
            (remaining / avgDaily).toInt() + 1
        }
        val maxDaily = report.days.maxOfOrNull { it.traveled } ?: 0.0
        val plannedSum = report.days.sumOf { it.planned.coerceAtLeast(0.0) }
        val onTrack = plannedSum <= 0.0 || report.totalTraveled >= plannedSum * ON_TRACK_RATIO
        val verdict = if (report.verdict == Campaign2Verdict.Clamped) {
            Campaign2Verdict.Clamped
        } else {
            Campaign2Verdict.Assumed
        }

        return RouteDigest(
            progress = progress,
            arrived = report.arrived,
            activeDays = activeDays,
            etaDays = eta,
            maxDaily = maxDaily,
            onTrack = onTrack,
            verdict = verdict,
        )
    }
}
