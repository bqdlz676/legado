package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.frameline.FrameLineEvent
import io.legado.app.core.host.frameline.FrameLineHost
import io.legado.app.core.host.frameline.FrameLineMark
import io.legado.app.core.host.frameline.FrameLineStage
import io.legado.app.core.host.frameline.FrameLineStats
import io.legado.app.core.host.frameline.LineResult

/**
 * 版心压线位 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把版心尺寸与内距翻译成 core [FrameLineHost] 事件；内框宽高、边距与缩版心判定
 * 收口在 core，本桥只回配线位结果。
 *
 * 口径：nowMs 仅打点不参与判定。
 */
class FrameLineBridge(
    private val host: FrameLineHost = FrameLineHost(),
) {

    /** 携入版心宽 / 高与内距，重算内框与边距。 */
    fun setPage(pageW: Int, pageH: Int, inset: Int, nowMs: Long): LineResult =
        host.dispatch(FrameLineEvent.SetPage(pageW = pageW, pageH = pageH, inset = inset, nowMs = nowMs))

    /** 复位到无版心态。 */
    fun reset(): LineResult = host.dispatch(FrameLineEvent.Reset)

    /** 当前线位结果只读视图。 */
    fun state(): LineResult = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): FrameLineStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): FrameLineMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): FrameLineStats = host.stats
}
