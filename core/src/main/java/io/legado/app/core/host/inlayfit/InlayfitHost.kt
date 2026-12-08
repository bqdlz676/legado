package io.legado.app.core.host.inlayfit

/**
 * 平齐度状态机迁移器（纯 JVM，纯整数算法；查询进结论出）。
 *
 * 迁移要点：
 * - 嵌片厚为负、封厚非正、嵌入深为负直接判 Failed，不参与凸出量计算；
 * - 嵌片厚为零判 Empty，不补默认值；
 * - 凸出量 = 嵌片厚 − 已嵌入深；|凸出量| ≤ 1 判平齐；
 * - 建议嵌入深取嵌片厚（压到与封面平齐），钳位到 [0, 嵌片厚]；
 * - 平齐判 Ready，凸出或下陷超容差判 Degraded。
 *
 * 边界兜底：非法输入不崩；重复查询覆盖上一轮结论，累计统计只增不减。
 */
class InlayfitHost {

    var state: FitReport = FitReport(0, false, 0, InlayfitStage.Empty, "")
        private set

    var stage: InlayfitStage = InlayfitStage.Empty
        private set

    var reason: String = ""
        private set

    var stats: InlayfitStats = InlayfitStats.Empty
        private set

    /** 查询入口：先计入事件总数，再按规则裁决。 */
    fun evaluate(query: FitQuery): FitReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val report = resolve(query)
        state = report
        stage = report.stage
        reason = report.reason
        return report
    }

    private fun resolve(query: FitQuery): FitReport {
        if (query.inlayThickness < 0 || query.coverThickness <= 0 || query.embedDepth < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return FitReport(
                protrusion = 0,
                flush = false,
                suggestedDepth = 0,
                stage = InlayfitStage.Failed,
                reason = "嵌片厚/封厚/嵌入深非法",
            )
        }
        if (query.inlayThickness == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return FitReport(
                protrusion = 0,
                flush = false,
                suggestedDepth = 0,
                stage = InlayfitStage.Empty,
                reason = "嵌片厚为零，缺厚度",
            )
        }
        val protrusion = query.inlayThickness - query.embedDepth
        val flush = abs(protrusion) <= FLUSH_TOLERANCE
        val suggestedDepth = query.inlayThickness.coerceIn(0, query.inlayThickness)
        return if (flush) {
            stats = stats.copy(
                readyCount = stats.readyCount + 1,
                flushCount = stats.flushCount + 1,
                totalProtrusion = stats.totalProtrusion + protrusion,
            )
            FitReport(
                protrusion = protrusion,
                flush = true,
                suggestedDepth = suggestedDepth,
                stage = InlayfitStage.Ready,
                reason = "与封面平齐",
            )
        } else {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                totalProtrusion = stats.totalProtrusion + protrusion,
            )
            FitReport(
                protrusion = protrusion,
                flush = false,
                suggestedDepth = suggestedDepth,
                stage = InlayfitStage.Degraded,
                reason = if (protrusion > 0) "高出封面，需压深" else "下陷过深，需抬升",
            )
        }
    }

    companion object {

        /** 整数绝对值，避免平台数学库依赖。 */
        fun abs(value: Int): Int = if (value < 0) -value else value
    }
}
