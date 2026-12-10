package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pageturneffect.PageTurnEffectHost
import io.legado.app.core.host.pageturneffect.PageTurnEffectStats
import io.legado.app.core.host.pageturneffect.PageTurnEvent
import io.legado.app.core.host.pageturneffect.TurnKind
import io.legado.app.core.host.pageturneffect.TurnMark
import io.legado.app.core.host.pageturneffect.TurnStage
import io.legado.app.core.host.pageturneffect.TurnState

/**
 * 翻页动效 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把触摸拖拽 / 动效类型 / 帧节拍翻译成 core [PageTurnEffectHost] 事件；
 * 未开始拖拽的拖拽由 core 安全拒绝，比例钳制与节拍收口在 core，本桥只回读动效快照。
 *
 * 口径：nowMs 由 Tick 事件入参携带，Host 不取系统时钟。
 */
class PageTurnEffectBridge(
    private val host: PageTurnEffectHost = PageTurnEffectHost(),
) {

    /** 开始一次拖拽，给定起始 x 坐标。 */
    fun beginDrag(x: Float): TurnState = host.dispatch(PageTurnEvent.BeginDrag(x))

    /** 拖拽到 x 坐标；未 BeginDrag 由 core 拒绝。 */
    fun drag(x: Float): TurnState = host.dispatch(PageTurnEvent.Drag(x))

    /** 结束拖拽并给出松手速度。 */
    fun endDrag(velocityPx: Float): TurnState = host.dispatch(PageTurnEvent.EndDrag(velocityPx))

    /** 切换动效类型。 */
    fun setKind(kind: TurnKind): TurnState = host.dispatch(PageTurnEvent.SetKind(kind))

    /** 推进一帧节拍。 */
    fun tick(nowMs: Long): TurnState = host.dispatch(PageTurnEvent.Tick(nowMs))

    /** 复位到初始快照。 */
    fun reset(): TurnState = host.dispatch(PageTurnEvent.Reset)

    /** 当前动效快照只读视图。 */
    fun state(): TurnState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): TurnStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): TurnMark = host.lastMark

    /** 视图宽高比（拖拽比例换算依据）。 */
    var aspectRatio: Float
        get() = host.viewAspectRatio
        set(value) { host.viewAspectRatio = value }

    /** 最近一次节拍时间戳。 */
    fun lastTickMs(): Long = host.lastTickMs

    /** 累计统计只读快照。 */
    fun stats(): PageTurnEffectStats = host.stats
}
