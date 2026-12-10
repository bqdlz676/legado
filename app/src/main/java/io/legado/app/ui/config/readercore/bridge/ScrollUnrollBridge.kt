package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.scrollunroll.UnrollEvent
import io.legado.app.core.host.scrollunroll.UnrollHostState
import io.legado.app.core.host.scrollunroll.UnrollMark
import io.legado.app.core.host.scrollunroll.UnrollSnapshot
import io.legado.app.core.host.scrollunroll.ScrollunrollHost
import io.legado.app.core.host.scrollunroll.ScrollunrollStats

/**
 * 卷轴展开 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把总长 / 已展开长 / 轴径翻译成 core [ScrollunrollHost] 评估事件；
 * 剩余长度、剩余圈数与展开百分比收口在 core，本桥只回读快照。
 *
 * 口径：nowMs 由事件入参携带；Host 状态为密封四态，快照由各子类型携带。
 */
class ScrollUnrollBridge(
    private val host: ScrollunrollHost = ScrollunrollHost(),
) {

    /** 评估一次卷轴展开进度。 */
    fun evaluate(totalLen: Long, unrolledLen: Long, axleDiameter: Int, nowMs: Long): UnrollHostState =
        host.dispatch(
            UnrollEvent.Evaluate(
                totalLen = totalLen,
                unrolledLen = unrolledLen,
                axleDiameter = axleDiameter,
                nowMs = nowMs,
            ),
        )

    /** 数据缺失，落 Failed。 */
    fun dataMissing(reason: String): UnrollHostState = host.dispatch(UnrollEvent.DataMissing(reason))

    /** 复位到 Empty 快照。 */
    fun reset(): UnrollHostState = host.dispatch(UnrollEvent.Reset)

    /** 当前密封状态只读视图。 */
    fun state(): UnrollHostState = host.state

    /** 从密封各态抽出的展开快照。 */
    fun snapshot(): UnrollSnapshot = when (val s = host.state) {
        is UnrollHostState.Ready -> s.snapshot
        is UnrollHostState.Degraded -> s.snapshot
        is UnrollHostState.Empty -> s.snapshot
        is UnrollHostState.Failed -> s.snapshot
    }

    /** 最近一次处置标记。 */
    fun mark(): UnrollMark = host.mark

    /** 累计统计只读快照。 */
    fun stats(): ScrollunrollStats = host.stats
}
