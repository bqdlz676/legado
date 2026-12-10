package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.linemark.LinemarkEvent
import io.legado.app.core.host.linemark.LinemarkHost
import io.legado.app.core.host.linemark.LinemarkMark
import io.legado.app.core.host.linemark.LinemarkStage
import io.legado.app.core.host.linemark.LinemarkStats
import io.legado.app.core.host.linemark.MarkState

/**
 * 批注线定位 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把正文偏移 / 页边距 / 行高 / 页高翻译成 core [LinemarkHost] 定位事件；
 * 页眉页脚带避让与相邻锚点碰撞判定收口在 core，本桥只回读定位结论。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class LineMarkBridge(
    private val host: LinemarkHost = LinemarkHost(),
) {

    /** 按偏移与版面参数计算各批注线纵向位置与避让标记。 */
    fun locate(
        offsets: List<Float>,
        marginTop: Float,
        marginBottom: Float,
        lineHeight: Float,
        pageHeight: Float,
        nowMs: Long,
    ): MarkState = host.dispatch(
        LinemarkEvent.Locate(
            offsets = offsets,
            marginTop = marginTop,
            marginBottom = marginBottom,
            lineHeight = lineHeight,
            pageHeight = pageHeight,
            nowMs = nowMs,
        ),
    )

    /** 清空定位结论。 */
    fun reset(): MarkState = host.dispatch(LinemarkEvent.Reset)

    /** 当前定位快照只读视图。 */
    fun state(): MarkState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): LinemarkStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): LinemarkMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): LinemarkStats = host.stats
}
