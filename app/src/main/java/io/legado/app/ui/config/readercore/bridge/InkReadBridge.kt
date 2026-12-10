package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.inkread.InkStroke
import io.legado.app.core.host.inkread.ReadEvent
import io.legado.app.core.host.inkread.ReadMark
import io.legado.app.core.host.inkread.ReadStage
import io.legado.app.core.host.inkread.ReadState
import io.legado.app.core.host.inkread.InkreadHost
import io.legado.app.core.host.inkread.InkreadStats

/**
 * 手写墨迹读取 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把笔画 / 简化阈值 / 重采样数翻译成 core [InkreadHost] 事件；
 * 折点简化与均匀重采样规则收口在 core，本桥只回读保留与重采样下标。
 */
class InkReadBridge(
    private val host: InkreadHost = InkreadHost(),
) {

    /** 笔画就绪：先均匀重采样，再按平方阈值简化。 */
    fun dataReady(stroke: InkStroke, thresholdSq: Long, resampleCount: Int): ReadState =
        host.dispatch(ReadEvent.DataReady(stroke, thresholdSq, resampleCount))

    /** 笔画数据缺失 / 无法装载，落 Failed。 */
    fun dataMissing(reason: String): ReadState = host.dispatch(ReadEvent.DataMissing(reason))

    /** 清空笔画与结果。 */
    fun reset(): ReadState = host.dispatch(ReadEvent.Reset)

    /** 当前简化结果快照只读视图。 */
    fun state(): ReadState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ReadStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ReadMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): InkreadStats = host.stats
}
