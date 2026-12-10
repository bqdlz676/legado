package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.linekern.KernGlyph
import io.legado.app.core.host.linekern.KernMark
import io.legado.app.core.host.linekern.KernState
import io.legado.app.core.host.linekern.LinekernEvent
import io.legado.app.core.host.linekern.LinekernHost
import io.legado.app.core.host.linekern.LinekernStage
import io.legado.app.core.host.linekern.LinekernStats

/**
 * 字距压缩 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把字形宽度序列翻译成 core [LinekernHost] 字距裁决；标点压缩、簇判定、
 * 原始 / 压缩总宽与节省宽度收口在 core，本桥只回读条目序列。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class LineKernBridge(
    private val host: LinekernHost = LinekernHost(),
) {

    /** 评估一组字形的字距压缩。 */
    fun kern(glyphs: List<KernGlyph>, nowMs: Long): KernState =
        host.dispatch(LinekernEvent.Kern(glyphs = glyphs, nowMs = nowMs))

    /** 清空压缩条目；累计统计不清零。 */
    fun reset(): KernState = host.dispatch(LinekernEvent.Reset)

    /** 当前压缩快照只读视图。 */
    fun state(): KernState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): LinekernStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): KernMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): LinekernStats = host.stats
}
