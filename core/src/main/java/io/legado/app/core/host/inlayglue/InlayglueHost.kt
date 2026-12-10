package io.legado.app.core.host.inlayglue

/**
 * 配胶状态机迁移器（纯 JVM，纯整数算法；查询进结论出）。
 *
 * 迁移要点：
 * - 胶量越界（<0 或 >1000）、面积为负或为零直接判 Failed，除零先判非法；
 * - 胶量为零判 Empty，不补默认胶量；
 * - 密度 = 胶量 / 面积（整数向下取整）；密度 > 700 判溢胶；
 * - 建议胶量 = 500 × 面积 / 1000，钳位到 [0, 1000]；
 * - 未溢胶判 Ready，溢胶判 Degraded。
 *
 * 边界兜底：非法输入不崩；重复查询覆盖上一轮结论，累计统计只增不减。
 */
class InlayglueHost {

    var state: GlueReport = GlueReport(0, false, 0, InlayglueStage.Empty, "")
        private set

    var stage: InlayglueStage = InlayglueStage.Empty
        private set

    var reason: String = ""
        private set

    var stats: InlayglueStats = InlayglueStats.Empty
        private set

    /** 查询入口：先计入事件总数，再按规则裁决。 */
    fun evaluate(query: GlueQuery): GlueReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val report = resolve(query)
        state = report
        stage = report.stage
        reason = report.reason
        return report
    }

    private fun resolve(query: GlueQuery): GlueReport {
        if (query.glueMg < 0 || query.glueMg > MAX_GLUE || query.areaMm2 < 0 || query.areaMm2 == 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return GlueReport(
                density = 0,
                overflow = false,
                suggestedGlue = 0,
                stage = InlayglueStage.Failed,
                reason = "胶量越界或面积非法",
            )
        }
        if (query.glueMg == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return GlueReport(
                density = 0,
                overflow = false,
                suggestedGlue = suggested(query.areaMm2),
                stage = InlayglueStage.Empty,
                reason = "胶量为零，待注胶",
            )
        }
        val density = query.glueMg / query.areaMm2
        val overflow = density > OVERFLOW_DENSITY
        val suggested = suggested(query.areaMm2)
        return if (overflow) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                overflowCount = stats.overflowCount + 1,
                totalGlue = stats.totalGlue + query.glueMg,
                totalArea = stats.totalArea + query.areaMm2,
            )
            GlueReport(
                density = density,
                overflow = true,
                suggestedGlue = suggested,
                stage = InlayglueStage.Degraded,
                reason = "胶量过密，溢胶风险",
            )
        } else {
            stats = stats.copy(
                readyCount = stats.readyCount + 1,
                totalGlue = stats.totalGlue + query.glueMg,
                totalArea = stats.totalArea + query.areaMm2,
            )
            GlueReport(
                density = density,
                overflow = false,
                suggestedGlue = suggested,
                stage = InlayglueStage.Ready,
                reason = "胶量适中",
            )
        }
    }

    /** 按目标密度折算建议胶量，钳位到 [0, MAX_GLUE]。 */
    private fun suggested(areaMm2: Int): Int {
        if (areaMm2 <= 0) return 0
        val raw = (TARGET_DENSITY.toLong() * areaMm2 / AREA_SCALE).toInt()
        return raw.coerceIn(0, MAX_GLUE)
    }

    companion object {

        /** 供测试核对：目标密度折算的建议胶量口径。 */
        fun suggestedFor(areaMm2: Int): Int {
            if (areaMm2 <= 0) return 0
            return (TARGET_DENSITY.toLong() * areaMm2 / AREA_SCALE).toInt().coerceIn(0, MAX_GLUE)
        }
    }
}
