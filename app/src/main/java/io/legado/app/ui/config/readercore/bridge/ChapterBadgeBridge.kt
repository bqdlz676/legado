package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.chapterbadge.BadgeStateBadge
import io.legado.app.core.host.chapterbadge.ChapterbadgeEvent
import io.legado.app.core.host.chapterbadge.ChapterbadgeHost
import io.legado.app.core.host.chapterbadge.ChapterbadgeMark
import io.legado.app.core.host.chapterbadge.ChapterbadgeStage
import io.legado.app.core.host.chapterbadge.ChapterbadgeState
import io.legado.app.core.host.chapterbadge.ChapterbadgeStats

/**
 * 章节徽标 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把目录侧章节状态序列翻译成 core [ChapterbadgeHost] 事件；状态档位归一、批注优先、
 * 平票次序、负下标丢弃、超 300 条裁限与汇总档位收口在 core，本桥只回读徽记序列与汇总。
 */
class ChapterBadgeBridge(
    private val host: ChapterbadgeHost = ChapterbadgeHost(),
) {

    /** 载入章节徽记序列；剔负下标、裁前 300、归一状态、汇总档位见 Host。 */
    fun dataReady(badges: List<BadgeStateBadge>): ChapterbadgeState =
        host.dispatch(ChapterbadgeEvent.DataReady(badges))

    /** 复位到无章节态；累计统计不清零。 */
    fun reset(): ChapterbadgeState = host.dispatch(ChapterbadgeEvent.Reset)

    /** 当前徽标快照只读视图。 */
    fun state(): ChapterbadgeState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ChapterbadgeStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ChapterbadgeMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ChapterbadgeStats = host.stats
}
