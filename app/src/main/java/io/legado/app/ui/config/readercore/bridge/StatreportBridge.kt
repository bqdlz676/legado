package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.statreport.ReportDelta
import io.legado.app.core.host.statreport.ReportEvent
import io.legado.app.core.host.statreport.ReportMark
import io.legado.app.core.host.statreport.ReportMetric
import io.legado.app.core.host.statreport.ReportStage
import io.legado.app.core.host.statreport.StatreportHost
import io.legado.app.core.host.statreport.StatreportStats

/**
 * 环比报表 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把上期 / 本期指标清单翻译成 core [StatreportHost] 事件；上期为零不可比、
 * 非法指标剔除、Up / Down / Flat / None 趋势判定全部收口在 core，本桥不抄第二套环比规则。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - [load] 先 DataReady 再 Assemble，一次装配出报表帧；空清单落 Empty，全非法落 Failed，
 *   含非法落 Degraded；[reset] 清指标与卡片，累计统计不清零（core 口径）。
 * - 视图帧 [StatreportReportView] 不可变：面板只回读 stage / reason / deltas / stats，
 *   不就地改判定、不复制趋势枚举。
 */
class StatreportBridge(
    private val host: StatreportHost = StatreportHost(),
) {

    /** 最近一帧报表视图；初始为 core 空载 Empty 态。 */
    private var view: StatreportReportView = emptyView()

    /** 载入指标并装配环比卡片；回执标记 / 四态 / 趋势以 core 回读为准。 */
    fun load(metrics: List<ReportMetric>): StatreportReportView {
        host.accept(ReportEvent.DataReady(metrics))
        val result = host.accept(ReportEvent.Assemble)
        view = StatreportReportView(
            deltas = host.card().deltas,
            stage = host.stage(),
            mark = result.mark,
            reason = reasonOf(host.stage()),
            stats = host.stats(),
            empty = host.card().deltas.isEmpty(),
        )
        return view
    }

    /** 复位到空载；累计统计不清零（core 口径）。 */
    fun reset(): StatreportReportView {
        host.accept(ReportEvent.Reset)
        view = emptyView()
        return view
    }

    /** 当前报表帧只读快照。 */
    fun snapshot(): StatreportReportView = view

    private fun emptyView(): StatreportReportView = StatreportReportView(
        deltas = emptyList(),
        stage = ReportStage.Empty,
        mark = ReportMark.EmptySource,
        reason = "暂无指标：尚未收到上期 / 本期读数",
        stats = StatreportStats.Empty,
        empty = true,
    )

    /** 四态人读原因；Ready 常规态给 null，面板不渲染原因行。 */
    private fun reasonOf(stage: ReportStage): String? = when (stage) {
        ReportStage.Empty -> "暂无指标：尚未收到上期 / 本期读数"
        ReportStage.Failed -> "指标全为非法，无法装配环比"
        ReportStage.Degraded -> "含被跳过的非法指标（上期 / 本期为负或未知指标）"
        ReportStage.Ready -> null
    }
}

/**
 * 一帧环比报表视图（app 上屏模型，纯数据）。
 *
 * @property deltas 本期装配出的单项环比结果（上期 / 本期 / 整数百分比 / 趋势）。
 * @property stage core 显式四态：Ready / Degraded / Empty / Failed。
 * @property mark core 装配回执标记：Ok / Degraded / Invalid / EmptySource。
 * @property reason 空态 / 失败态人读原因；常规态为 null。
 * @property stats core 累计统计只读快照（上升 / 下降 / 持平 / 不可比计数）。
 * @property empty 是否无可展示指标（无读数空态判定位）。
 */
data class StatreportReportView(
    val deltas: List<ReportDelta>,
    val stage: ReportStage,
    val mark: ReportMark,
    val reason: String?,
    val stats: StatreportStats,
    val empty: Boolean,
)
