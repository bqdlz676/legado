package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readingtheme.ReadingThemeEvent
import io.legado.app.core.host.readingtheme.ReadingThemeHost
import io.legado.app.core.host.readingtheme.ReadingThemeStats
import io.legado.app.core.host.readingtheme.ThemeKind
import io.legado.app.core.host.readingtheme.ThemeMark
import io.legado.app.core.host.readingtheme.ThemePalette
import io.legado.app.core.host.readingtheme.ThemeStage
import io.legado.app.core.host.readingtheme.ThemeState

/**
 * 阅读主题 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把主题种类 / 自动夜间 / 光感读数 / 调色板覆盖翻译成 core [ReadingThemeHost] 事件；
 * 滞回切夜、对比度门槛与覆盖规则收口在 core，本桥只回读主题快照。
 */
class ReadingThemeBridge(
    private val host: ReadingThemeHost = ReadingThemeHost(),
) {

    /** 显式切换主题种类；同种类重复下发幂等。 */
    fun setKind(kind: ThemeKind): ThemeState = host.dispatch(ReadingThemeEvent.SetKind(kind))

    /** 开关自动夜间；关闭后光感事件一律被忽略。 */
    fun autoNight(on: Boolean): ThemeState = host.dispatch(ReadingThemeEvent.AutoNight(on))

    /** 上报光感读数（lux 整数）；自动夜间关闭时被忽略。 */
    fun lightLevel(lux: Int): ThemeState = host.dispatch(ReadingThemeEvent.LightLevel(lux))

    /** 覆盖调色板；只改颜色不改主题种类，对比度不足 4.5 计低对比。 */
    fun override(palette: ThemePalette): ThemeState =
        host.dispatch(ReadingThemeEvent.Override(palette))

    /** 复位到初始快照。 */
    fun reset(): ThemeState = host.dispatch(ReadingThemeEvent.Reset)

    /** 当前主题快照只读视图。 */
    fun state(): ThemeState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ThemeStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ThemeMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadingThemeStats = host.stats
}
