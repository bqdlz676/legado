package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pageruler.RulerEvent
import io.legado.app.core.host.pageruler.RulerSpec
import io.legado.app.core.host.pageruler.RulerState
import io.legado.app.core.host.pageruler.PagerulerHost
import io.legado.app.core.host.pageruler.RulerMark
import io.legado.app.core.host.pageruler.RulerStage
import io.legado.app.core.host.pageruler.RulerStats

/**
 * 行标尺 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把排版规格翻译成 core [PagerulerHost] 测量事件；基线排布、每屏行数与底部余量
 * 收口在 core，本桥只回读标尺快照。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class PageRulerBridge(
    private val host: PagerulerHost = PagerulerHost(),
) {

    /** 按字高 / 行距 / 段间距 / 页边距 / 视口高重算基线与可容行数。 */
    fun measure(spec: RulerSpec, nowMs: Long): RulerState =
        host.dispatch(RulerEvent.Measure(spec = spec, nowMs = nowMs))

    /** 测量途中报错；已有基线保留不回滚。 */
    fun fail(reason: String): RulerState = host.dispatch(RulerEvent.Fail(reason))

    /** 复位到初始快照。 */
    fun reset(): RulerState = host.dispatch(RulerEvent.Reset)

    /** 当前标尺快照只读视图。 */
    fun state(): RulerState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): RulerStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): RulerMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): RulerStats = host.stats
}
