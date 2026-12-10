package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pagetheme.PagethemeHost
import io.legado.app.core.host.pagetheme.ThemeEvent
import io.legado.app.core.host.pagetheme.ThemeMark
import io.legado.app.core.host.pagetheme.ThemeStage
import io.legado.app.core.host.pagetheme.ThemeState
import io.legado.app.core.host.pagetheme.ThemeStats

/**
 * 页面主题 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把主题切换 / 失败回执翻译成 core [PagethemeHost] 事件；令牌查表、时长钳位、
 * 上一主题记录收口在 core，本桥只回读当前主题快照。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class PageThemeBridge(
    private val host: PagethemeHost = PagethemeHost(),
) {

    /** 切换到指定主题；transitionMs < 0 时取主题默认时长。 */
    fun switch(kind: String, transitionMs: Int, nowMs: Long): ThemeState =
        host.dispatch(ThemeEvent.Switch(kind = kind, transitionMs = transitionMs, nowMs = nowMs))

    /** 切换途中报错；已有令牌保留不回滚。 */
    fun fail(reason: String): ThemeState = host.dispatch(ThemeEvent.Fail(reason))

    /** 复位到初始快照。 */
    fun reset(): ThemeState = host.dispatch(ThemeEvent.Reset)

    /** 当前主题快照只读视图。 */
    fun state(): ThemeState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ThemeStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ThemeMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ThemeStats = host.stats
}
