package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readseal.ReadsealEvent
import io.legado.app.core.host.readseal.ReadsealHost
import io.legado.app.core.host.readseal.ReadsealMark
import io.legado.app.core.host.readseal.ReadsealStage
import io.legado.app.core.host.readseal.ReadsealState
import io.legado.app.core.host.readseal.ReadsealStats

/**
 * 读印位 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把章数 / 批注章数 / 印距翻译成 core [ReadsealHost] 事件；每 3 章一枚印、批注印标、
 * 印距 [4, 24] dp 钳制、超 40 枚裁尾等规则收口在 core，本桥只回读印位序列与统计。
 */
class ReadSealBridge(
    private val host: ReadsealHost = ReadsealHost(),
) {

    /** 载入章节数据；[chapters] 为章数，[annotatedCount] 为带批注章数。 */
    fun dataReady(chapters: Int, annotatedCount: Int): ReadsealState =
        host.dispatch(ReadsealEvent.DataReady(chapters = chapters, annotatedCount = annotatedCount))

    /** 调整印位间距 dp；越界由 core 钳到 [4, 24]。 */
    fun setGap(v: Float): ReadsealState = host.dispatch(ReadsealEvent.SetGap(v))

    /** 复位到无章态；累计统计不清零。 */
    fun reset(): ReadsealState = host.dispatch(ReadsealEvent.Reset)

    /** 当前读印快照只读视图。 */
    fun state(): ReadsealState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ReadsealStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ReadsealMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadsealStats = host.stats
}
