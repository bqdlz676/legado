package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.scrollbeat.BeatEvent
import io.legado.app.core.host.scrollbeat.BeatMark
import io.legado.app.core.host.scrollbeat.BeatStage
import io.legado.app.core.host.scrollbeat.BeatState
import io.legado.app.core.host.scrollbeat.ScrollBeatHost
import io.legado.app.core.host.scrollbeat.ScrollBeatStats

/**
 * 滚动惯性 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把拖拽 / 松手 / 甩动 / 帧节拍 / 边界上限翻译成 core [ScrollBeatHost] 事件；
 * 惯性衰减、边界越界判定、顶 / 底吸附收口在 core，本桥只回读偏移与速度。
 */
class ScrollBeatBridge(
    private val host: ScrollBeatHost = ScrollBeatHost(),
) {

    /** 拖拽一段位移与时间间隔。 */
    fun drag(deltaPx: Int, dtMs: Int): BeatState =
        host.dispatch(BeatEvent.Drag(deltaPx = deltaPx, dtMs = dtMs))

    /** 松手，退出拖拽态。 */
    fun release(): BeatState = host.dispatch(BeatEvent.Release)

    /** 以给定速度甩动。 */
    fun fling(velocityPx: Float): BeatState = host.dispatch(BeatEvent.Fling(velocityPx))

    /** 推进一帧节拍。 */
    fun tick(nowMs: Long, dtMs: Int): BeatState =
        host.dispatch(BeatEvent.Tick(nowMs = nowMs, dtMs = dtMs))

    /** 设定内容可滚上限。 */
    fun clamp(maxPx: Int): BeatState = host.dispatch(BeatEvent.Clamp(maxPx))

    /** 当前滚动快照只读视图。 */
    fun state(): BeatState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): BeatStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): BeatMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ScrollBeatStats = host.stats
}
