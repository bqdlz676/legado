package io.legado.app.ui2.statspage.state

import io.legado.app.core.host.statreport.ReportCard
import io.legado.app.core.host.statreport.ReportDelta
import io.legado.app.core.host.statreport.ReportMetric

/**
 * 落文 · 统计台账汇总 app 面门面（纯 JVM，可单测）。
 *
 * 环比百分比 / 趋势判定规则收口在 core [StatreportHost]，经 [StatsReportBridge] 转发；
 * 本对象不重复实现第二份。指标数据源（上期 / 本期读数）仍归 app 侧采集，core 不碰存储。
 */
object StatsReport {

    /**
     * 一次装配：源指标就绪后按上期 vs 本期生成环比卡片。
     * 非法指标（负上期 / 负本期 / 未知指标 id）由 Host 剔除并降级；卡片顺序沿用源清单。
     */
    fun assemble(metrics: List<ReportMetric>): ReportCard {
        val bridge = StatsReportBridge()
        bridge.dataReady(metrics)
        return bridge.assemble().card
    }

    /** 单项环比：上期 vs 本期；上期为零不可比，趋势记 None。 */
    fun delta(metric: ReportMetric): ReportDelta = StatsReportBridge().delta(metric)
}
