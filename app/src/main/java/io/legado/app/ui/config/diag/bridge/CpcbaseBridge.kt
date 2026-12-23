package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.cpcbase.BaseMeasure
import io.legado.app.core.host.cpcbase.BasePolygon
import io.legado.app.core.host.cpcbase.BaseStage
import io.legado.app.core.host.cpcbase.CpcbaseEvent
import io.legado.app.core.host.cpcbase.CpcbaseHost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 根据地多边形度量 app ↔ core 接线桥（纯 JVM，全程整数）。
 *
 * 职责：把顶点坐标对与缩放千分比翻译成 core [CpcbaseHost.dispatch] 度量事件；
 * 鞋带公式 / 重心 / 退化判定收口在 core，本桥只回读快照与统计。
 */
class CpcbaseBridge(
    private val host: CpcbaseHost = CpcbaseHost(),
) {

    /** 按顶点列与千分比度量；两轴不等长 / 顶点不足 / 千分比越界由 core 判 Failed。 */
    fun measure(xs: List<Int>, ys: List<Int>, scalePermille: Int, nowMs: Long) {
        host.dispatch(
            CpcbaseEvent.Measure(
                BasePolygon(xs = xs, ys = ys, scalePermille = scalePermille, nowMs = nowMs),
            ),
        )
    }

    /** 复位：清空度量快照，累计统计不清零。 */
    fun reset() {
        host.dispatch(CpcbaseEvent.Reset)
    }

    private fun stageName(stage: BaseStage): String = when (stage) {
        is BaseStage.Ready -> "Ready"
        is BaseStage.Degraded -> "Degraded"
        is BaseStage.Empty -> "Empty"
        is BaseStage.Failed -> "Failed"
    }

    /** 当前 core 显式状态名。 */
    fun stageName(): String = stageName(host.stage)

    /** Failed 原因码；常规态为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> = host.stats.snapshot()

    private fun summaryOf(measure: BaseMeasure): String =
        "顶点 ${measure.pointCount} · 面积 ${measure.area} · 缩放 ${measure.scaledArea} · 重心 (${measure.centerX}, ${measure.centerY})"

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val stage = host.stage
        val summary = when (stage) {
            is BaseStage.Ready -> summaryOf(stage.measure)
            is BaseStage.Degraded -> summaryOf(stage.measure)
            is BaseStage.Empty -> "空轮廓"
            is BaseStage.Failed -> reason()
        }
        return DiagBlock(
            hostKey = "cpcbase",
            title = "多边形度量",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
