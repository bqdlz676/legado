package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.rubyline.RubylineEvent
import io.legado.app.core.host.rubyline.RubylineHost
import io.legado.app.core.host.rubyline.RubyLineMark
import io.legado.app.core.host.rubyline.RubylineStage
import io.legado.app.core.host.rubyline.RubyLineState
import io.legado.app.core.host.rubyline.RubylineStats

/**
 * 注音行排 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把单元高度 / 行高 / 行宽 / 单元宽度 / 单元数翻译成 core [RubylineHost] 分行事件；
 * 分行容量、纵向留白与基线偏移收口在 core，本桥只回读行排结论。
 */
class RubyLineBridge(
    private val host: RubylineHost = RubylineHost(),
) {

    /** 按单元与行规格计算分行与留白。 */
    fun line(
        unitHeight: Int,
        lineHeight: Int,
        maxWidth: Int,
        unitWidth: Int,
        unitCount: Int,
        nowMs: Long,
    ): RubyLineState = host.dispatch(
        RubylineEvent.Line(
            unitHeight = unitHeight,
            lineHeight = lineHeight,
            maxWidth = maxWidth,
            unitWidth = unitWidth,
            unitCount = unitCount,
            nowMs = nowMs,
        ),
    )

    /** 复位到空快照。 */
    fun reset(): RubyLineState = host.dispatch(RubylineEvent.Reset)

    /** 当前行排结论快照只读视图。 */
    fun state(): RubyLineState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): RubylineStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): RubyLineMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): RubylineStats = host.stats
}
