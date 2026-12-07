package io.legado.app.core.host.inlaycut

/**
 * 挖槽公差状态机迁移器（纯 JVM，纯整数算法；查询进结论出）。
 *
 * 迁移要点：
 * - 尺寸或公差为负、公差超上限直接判 Failed，不参与过盈计算；
 * - 嵌片宽或高为零判 Empty，不补默认值；
 * - 过盈宽 = 嵌片宽 − 槽宽，过盈高 = 嵌片高 − 槽高；
 * - 任一轴 |过盈| > 公差判 Degraded 并标记 needTrim；两轴均在公差内判 Ready；
 * - 建议槽宽高按双边公差留量：嵌片尺寸 + 2×公差。
 *
 * 边界兜底：非法输入不崩；重复核对覆盖上一轮结论，累计统计只增不减。
 */
class InlaycutHost {

    var state: CutReport = CutReport(0, 0, 0, 0, 0, 0, false, InlaycutStage.Empty, "")
        private set

    var stage: InlaycutStage = InlaycutStage.Empty
        private set

    var reason: String = ""
        private set

    var stats: InlaycutStats = InlaycutStats.Empty
        private set

    /** 查询入口：先计入事件总数，再按规则裁决。 */
    fun evaluate(query: CutQuery): CutReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val report = resolve(query)
        state = report
        stage = report.stage
        reason = report.reason
        return report
    }

    private fun resolve(query: CutQuery): CutReport {
        if (query.inlayW < 0 || query.inlayH < 0 || query.slotW < 0 || query.slotH < 0 ||
            query.tolerance < 0 || query.tolerance > MAX_TOLERANCE
        ) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return CutReport(
                slotW = query.slotW,
                slotH = query.slotH,
                suggestSlotW = 0,
                suggestSlotH = 0,
                interferenceW = 0,
                interferenceH = 0,
                needTrim = false,
                stage = InlaycutStage.Failed,
                reason = "嵌片/槽/公差存在负值或超上限",
            )
        }
        if (query.inlayW == 0 || query.inlayH == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return CutReport(
                slotW = query.slotW,
                slotH = query.slotH,
                suggestSlotW = 0,
                suggestSlotH = 0,
                interferenceW = 0,
                interferenceH = 0,
                needTrim = false,
                stage = InlaycutStage.Empty,
                reason = "嵌片宽或高为零，缺尺寸",
            )
        }
        val interferenceW = query.inlayW - query.slotW
        val interferenceH = query.inlayH - query.slotH
        val suggestSlotW = query.inlayW + 2 * query.tolerance
        val suggestSlotH = query.inlayH + 2 * query.tolerance
        val trim = over(interferenceW, query.tolerance) || over(interferenceH, query.tolerance)
        return if (trim) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                trimCount = stats.trimCount + 1,
                totalInterferenceW = stats.totalInterferenceW + interferenceW,
                totalInterferenceH = stats.totalInterferenceH + interferenceH,
            )
            CutReport(
                slotW = query.slotW,
                slotH = query.slotH,
                suggestSlotW = suggestSlotW,
                suggestSlotH = suggestSlotH,
                interferenceW = interferenceW,
                interferenceH = interferenceH,
                needTrim = true,
                stage = InlaycutStage.Degraded,
                reason = "超公差，需二次修边",
            )
        } else {
            stats = stats.copy(
                readyCount = stats.readyCount + 1,
                totalInterferenceW = stats.totalInterferenceW + interferenceW,
                totalInterferenceH = stats.totalInterferenceH + interferenceH,
            )
            CutReport(
                slotW = query.slotW,
                slotH = query.slotH,
                suggestSlotW = suggestSlotW,
                suggestSlotH = suggestSlotH,
                interferenceW = interferenceW,
                interferenceH = interferenceH,
                needTrim = false,
                stage = InlaycutStage.Ready,
                reason = "公差内贴合",
            )
        }
    }

    companion object {

        /** 整数绝对值，避免平台数学库依赖。 */
        fun abs(value: Int): Int = if (value < 0) -value else value

        /** 单轴是否超公差：|过盈| > 公差。 */
        fun over(interference: Int, tolerance: Int): Boolean = abs(interference) > tolerance
    }
}
