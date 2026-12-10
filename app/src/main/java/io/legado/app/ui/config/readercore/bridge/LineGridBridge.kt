package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.linegrid.GridState
import io.legado.app.core.host.linegrid.LinegridEvent
import io.legado.app.core.host.linegrid.LinegridHost
import io.legado.app.core.host.linegrid.LinegridMark
import io.legado.app.core.host.linegrid.LinegridStage
import io.legado.app.core.host.linegrid.LinegridStats

/**
 * 行网格 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把排版测量参数翻译成 core [LinegridHost] 布局事件；基线行排布、首行缩进 / 尾隙
 * 越界判定收口在 core，本桥只回读行序列与内容高度。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class LineGridBridge(
    private val host: LinegridHost = LinegridHost(),
) {

    /** 按行数 / 行高 / 基线 / 首行缩进 / 尾隙做一次网格布局。 */
    fun layout(
        lineCount: Int,
        lineHeight: Float,
        baseline: Float,
        firstDrop: Float,
        tailSpace: Float,
        nowMs: Long,
    ): GridState = host.dispatch(
        LinegridEvent.Layout(
            lineCount = lineCount,
            lineHeight = lineHeight,
            baseline = baseline,
            firstDrop = firstDrop,
            tailSpace = tailSpace,
            nowMs = nowMs,
        ),
    )

    /** 清空网格；累计统计不清零。 */
    fun reset(): GridState = host.dispatch(LinegridEvent.Reset)

    /** 当前网格快照只读视图。 */
    fun state(): GridState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): LinegridStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): LinegridMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): LinegridStats = host.stats
}
