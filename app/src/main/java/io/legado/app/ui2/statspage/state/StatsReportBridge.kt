package io.legado.app.ui2.statspage.state

import io.legado.app.core.host.statreport.ReportCard
import io.legado.app.core.host.statreport.ReportDelta
import io.legado.app.core.host.statreport.ReportEvent
import io.legado.app.core.host.statreport.ReportMetric
import io.legado.app.core.host.statreport.ReportResult
import io.legado.app.core.host.statreport.ReportStage
import io.legado.app.core.host.statreport.StatreportHost
import io.legado.app.core.host.statreport.StatreportStats

/**
 * 台账汇总 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把上期 / 本期指标清单翻译成 core [StatreportHost] 事件；合法性剔除、整数百分比
 * 截断、环比趋势封闭、源序保留、四态迁移规则全部收口在 core，本桥不抄第二份。
 *
 * 持有方式：汇总装配为无状态门面，每次装配经构造缝起新桥；Host 为桥内部私有字段。
 */
class StatsReportBridge(
    private val host: StatreportHost = StatreportHost(),
) {

    /** 源指标就绪，替换内部全量。 */
    fun dataReady(metrics: List<ReportMetric>): ReportResult =
        host.accept(ReportEvent.DataReady(metrics))

    /** 按上期 vs 本期装配环比卡片。 */
    fun assemble(): ReportResult = host.accept(ReportEvent.Assemble)

    /** 复位：清空指标与卡片；累计统计不清零。 */
    fun reset(): ReportResult = host.accept(ReportEvent.Reset)

    /** 当前卡片只读快照。 */
    fun card(): ReportCard = host.card()

    /** 宿主四态。 */
    fun stage(): ReportStage = host.stage()

    /** 累计统计只读快照。 */
    fun stats(): StatreportStats = host.stats()

    /** 单项环比纯函数（不上账、不改卡片）；委托 core 同口径计算。 */
    fun delta(metric: ReportMetric): ReportDelta = host.delta(metric)
}
