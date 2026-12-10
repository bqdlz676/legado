package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.scrollrod.RodEvent
import io.legado.app.core.host.scrollrod.RodHostState
import io.legado.app.core.host.scrollrod.RodMark
import io.legado.app.core.host.scrollrod.RodSnapshot
import io.legado.app.core.host.scrollrod.ScrollrodHost
import io.legado.app.core.host.scrollrod.ScrollrodStats

/**
 * 卷轴余量 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把滚轴宽 / 杆长 / 已露端翻译成 core [ScrollrodHost] 评估事件；
 * 余量缺口、建议外露与安全余量判定收口在 core，本桥只回读快照。
 *
 * 口径：nowMs 由事件入参携带；Host 状态为密封四态，快照由各子类型携带。
 */
class ScrollRodBridge(
    private val host: ScrollrodHost = ScrollrodHost(),
) {

    /** 评估一次滚轴余量与建议外露。 */
    fun evaluate(width: Int, rodLen: Int, exposedEnd: Int, nowMs: Long): RodHostState =
        host.dispatch(RodEvent.Evaluate(width = width, rodLen = rodLen, exposedEnd = exposedEnd, nowMs = nowMs))

    /** 数据缺失，落 Failed。 */
    fun dataMissing(reason: String): RodHostState = host.dispatch(RodEvent.DataMissing(reason))

    /** 复位到 Empty 快照。 */
    fun reset(): RodHostState = host.dispatch(RodEvent.Reset)

    /** 当前密封状态只读视图。 */
    fun state(): RodHostState = host.state

    /** 从密封各态抽出的余量快照。 */
    fun snapshot(): RodSnapshot = when (val s = host.state) {
        is RodHostState.Ready -> s.snapshot
        is RodHostState.Degraded -> s.snapshot
        is RodHostState.Empty -> s.snapshot
        is RodHostState.Failed -> s.snapshot
    }

    /** 最近一次处置标记。 */
    fun mark(): RodMark = host.mark

    /** 累计统计只读快照。 */
    fun stats(): ScrollrodStats = host.stats
}
