package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.linehanging.HangingState
import io.legado.app.core.host.linehanging.LinehangingEvent
import io.legado.app.core.host.linehanging.LinehangingHost
import io.legado.app.core.host.linehanging.LinehangingMark
import io.legado.app.core.host.linehanging.LinehangingStage
import io.legado.app.core.host.linehanging.LinehangingStats

/**
 * 避头尾悬挂 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把文本与切点翻译成 core [LinehangingHost] 分析事件；首尾禁则悬挂 / 挤压 / 首尾冲突
 * 判定收口在 core，本桥只回读历史判定序列。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class LineHangingBridge(
    private val host: LinehangingHost = LinehangingHost(),
) {

    /** 评估文本在切点 cutIndex 处是否需要悬挂或挤压。 */
    fun analyze(text: String, cutIndex: Int, nowMs: Long): HangingState =
        host.dispatch(LinehangingEvent.Analyze(text = text, cutIndex = cutIndex, nowMs = nowMs))

    /** 清空判定序列。 */
    fun reset(): HangingState = host.dispatch(LinehangingEvent.Reset)

    /** 当前判定快照只读视图。 */
    fun state(): HangingState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): LinehangingStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): LinehangingMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): LinehangingStats = host.stats
}
