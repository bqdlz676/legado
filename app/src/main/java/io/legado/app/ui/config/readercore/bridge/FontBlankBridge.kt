package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.fontblank.BlankReason
import io.legado.app.core.host.fontblank.FontblankEvent
import io.legado.app.core.host.fontblank.FontblankHost
import io.legado.app.core.host.fontblank.FontblankStage
import io.legado.app.core.host.fontblank.FontblankState
import io.legado.app.core.host.fontblank.FontblankStats

/**
 * 字号空态 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把字号 / 屏宽 / 损坏标志翻译成 core [FontblankHost] 评估事件；
 * 字号超界、屏宽过窄、设置损坏三类空态判定与回退档位收口在 core，本桥只回读空态快照。
 */
class FontBlankBridge(
    private val host: FontblankHost = FontblankHost(),
) {

    /** 评估一次设置；corruptFlag 非 0 表示设置损坏。 */
    fun evaluate(sizeX10: Int, widthPx: Int, corruptFlag: Int): FontblankState =
        host.dispatch(FontblankEvent.Evaluate(sizeX10 = sizeX10, widthPx = widthPx, corruptFlag = corruptFlag))

    /** 复位到初始快照。 */
    fun reset(): FontblankState = host.dispatch(FontblankEvent.Reset)

    /** 当前空态快照只读视图。 */
    fun state(): FontblankState = host.state

    /** 空态原因码。 */
    fun reason(): BlankReason = host.state.reason

    /** 宿主显式状态枚举。 */
    fun stage(): FontblankStage = host.stage

    /** 累计统计只读快照。 */
    fun stats(): FontblankStats = host.stats
}
