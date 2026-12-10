package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readerchrome.ChromeEvent
import io.legado.app.core.host.readerchrome.ChromeMark
import io.legado.app.core.host.readerchrome.ChromeStage
import io.legado.app.core.host.readerchrome.ChromeState
import io.legado.app.core.host.readerchrome.ReaderChromeHost
import io.legado.app.core.host.readerchrome.ReaderChromeStats

/**
 * 阅读页顶底栏显隐 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把切换 / 显隐 / 定时隐藏 / 心跳 / 压制翻译成 core [ReaderChromeHost] 事件；
 * 压制期拒收、顺延窗口、到点自动隐藏、已隐幂等等规则收口在 core，本桥只回读栏位快照。
 *
 * 口径：所有毫秒时刻由事件入参携带，Host 不取系统时钟。
 */
class ReaderChromeBridge(
    private val host: ReaderChromeHost = ReaderChromeHost(),
) {

    /** 同时翻转顶、底栏显隐。 */
    fun toggle(): ChromeState = host.dispatch(ChromeEvent.Toggle)

    /** 顶底栏一并置可见。 */
    fun show(): ChromeState = host.dispatch(ChromeEvent.Show)

    /** 顶底栏一并置隐藏；已隐状态下幂等空转。 */
    fun hide(): ChromeState = host.dispatch(ChromeEvent.Hide)

    /** 排期自动隐藏：到期时刻 = atMs + delayMs；距上次交互过近由 core 顺延。 */
    fun scheduleHide(atMs: Long, delayMs: Long): ChromeState =
        host.dispatch(ChromeEvent.ScheduleHide(atMs = atMs, delayMs = delayMs))

    /** 心跳：到达 / 越过到期时刻即自动隐藏两栏。 */
    fun tick(nowMs: Long): ChromeState = host.dispatch(ChromeEvent.Tick(nowMs))

    /** 压制开关：on=true 期间拒收 Show / Hide / Toggle。 */
    fun suppress(on: Boolean): ChromeState = host.dispatch(ChromeEvent.Suppress(on))

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): ChromeState = host.dispatch(ChromeEvent.Reset)

    /** 当前栏位快照只读视图。 */
    fun state(): ChromeState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ChromeStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ChromeMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): ReaderChromeStats = host.stats
}
