package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.scrollsway.SwayEvent
import io.legado.app.core.host.scrollsway.SwayHostState
import io.legado.app.core.host.scrollsway.SwayMark
import io.legado.app.core.host.scrollsway.SwaySnapshot
import io.legado.app.core.host.scrollsway.ScrollswayHost
import io.legado.app.core.host.scrollsway.ScrollswayStats

/**
 * 摆动惯性 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把初速度 / 阻尼系数翻译成 core [ScrollswayHost] 评估事件；
 * 余速、回弹帧数与过冲判定收口在 core，本桥只回读快照。
 *
 * 口径：nowMs 由事件入参携带；Host 状态为密封四态，快照由各子类型携带。
 */
class ScrollSwayBridge(
    private val host: ScrollswayHost = ScrollswayHost(),
) {

    /** 评估一次摆动惯性衰减。 */
    fun evaluate(speed: Int, damping: Int, nowMs: Long): SwayHostState =
        host.dispatch(SwayEvent.Evaluate(speed = speed, damping = damping, nowMs = nowMs))

    /** 数据缺失，落 Failed。 */
    fun dataMissing(reason: String): SwayHostState = host.dispatch(SwayEvent.DataMissing(reason))

    /** 复位到 Empty 快照。 */
    fun reset(): SwayHostState = host.dispatch(SwayEvent.Reset)

    /** 当前密封状态只读视图。 */
    fun state(): SwayHostState = host.state

    /** 从密封各态抽出的惯性快照。 */
    fun snapshot(): SwaySnapshot = when (val s = host.state) {
        is SwayHostState.Ready -> s.snapshot
        is SwayHostState.Degraded -> s.snapshot
        is SwayHostState.Empty -> s.snapshot
        is SwayHostState.Failed -> s.snapshot
    }

    /** 最近一次处置标记。 */
    fun mark(): SwayMark = host.mark

    /** 累计统计只读快照。 */
    fun stats(): ScrollswayStats = host.stats
}
