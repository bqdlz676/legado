package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pageshow.ShowElement
import io.legado.app.core.host.pageshow.ShowEvent
import io.legado.app.core.host.pageshow.PageshowHost
import io.legado.app.core.host.pageshow.ShowMark
import io.legado.app.core.host.pageshow.ShowMode
import io.legado.app.core.host.pageshow.ShowStage
import io.legado.app.core.host.pageshow.ShowState
import io.legado.app.core.host.pageshow.ShowStats

/**
 * 显示元素显隐 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把模式解析 / 手动覆盖翻译成 core [ShowHost] 事件；基线可见性、覆盖持久化与
 * 隐藏计数规则收口在 core，本桥只回读可见性矩阵。
 */
class PageShowBridge(
    private val host: PageshowHost = PageshowHost(),
) {

    /** 按给定模式解析一版可见性矩阵。 */
    fun resolve(mode: ShowMode, nowMs: Long): ShowState =
        host.dispatch(ShowEvent.Resolve(mode = mode, nowMs = nowMs))

    /** 手动覆盖某个元素可见性；覆盖在下次复位前持续生效。 */
    fun toggle(element: ShowElement, visible: Boolean, nowMs: Long): ShowState =
        host.dispatch(ShowEvent.Toggle(element = element, visible = visible, nowMs = nowMs))

    /** 解析途中报错；已有矩阵保留不回滚。 */
    fun fail(reason: String): ShowState = host.dispatch(ShowEvent.Fail(reason))

    /** 复位到初始快照。 */
    fun reset(): ShowState = host.dispatch(ShowEvent.Reset)

    /** 当前可见性矩阵快照只读视图。 */
    fun state(): ShowState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ShowStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ShowMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ShowStats = host.stats
}
