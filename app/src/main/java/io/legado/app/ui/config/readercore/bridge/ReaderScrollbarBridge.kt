package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readerscrollbar.ReaderScrollbarHost
import io.legado.app.core.host.readerscrollbar.ReaderScrollbarStats
import io.legado.app.core.host.readerscrollbar.ScrollbarEvent
import io.legado.app.core.host.readerscrollbar.ScrollbarMark
import io.legado.app.core.host.readerscrollbar.ScrollbarStage
import io.legado.app.core.host.readerscrollbar.ScrollbarState

/**
 * 阅读器滚动条 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把布局测量 / 滚动 / 拖动翻译成 core [ReaderScrollbarHost] 事件；滑块可见性、偏移钳制、
 * 滑块高度防除零、拖动中忽略滚动、进度分母为 0 取 0.0 等规则收口在 core，本桥只回读快照。
 */
class ReaderScrollbarBridge(
    private val host: ReaderScrollbarHost = ReaderScrollbarHost(),
) {

    /** 布局测量完成：内容高度与视口高度（像素）。 */
    fun measure(content: Int, viewport: Int): ScrollbarState =
        host.dispatch(ScrollbarEvent.Measure(content = content, viewport = viewport))

    /** 编程式滚动到指定偏移（像素）；拖动中被 core 忽略。 */
    fun scroll(offset: Int): ScrollbarState = host.dispatch(ScrollbarEvent.Scroll(offset))

    /** 按住滑块，进入拖动。 */
    fun beginDrag(): ScrollbarState = host.dispatch(ScrollbarEvent.BeginDrag)

    /** 拖动到指定偏移（像素）。 */
    fun dragTo(offset: Int): ScrollbarState = host.dispatch(ScrollbarEvent.DragTo(offset))

    /** 抬手结束拖动。 */
    fun endDrag(): ScrollbarState = host.dispatch(ScrollbarEvent.EndDrag)

    /** 复位到未测量初始快照；累计统计不清零。 */
    fun reset(): ScrollbarState = host.dispatch(ScrollbarEvent.Reset)

    /** 当前滚动位置快照只读视图。 */
    fun state(): ScrollbarState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ScrollbarStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ScrollbarMark = host.lastMark

    /** 滑块高度（像素），下限由 core 收口。 */
    fun thumbHeight(): Int = host.thumbHeight

    /** 滚动进度 [0.0, 1.0]；分母为 0 取 0.0。 */
    fun progress(): Double = host.progress

    /** 累计统计只读快照。 */
    fun stats(): ReaderScrollbarStats = host.stats
}
