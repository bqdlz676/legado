package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pagemini.MiniEvent
import io.legado.app.core.host.pagemini.MiniMark
import io.legado.app.core.host.pagemini.MiniStage
import io.legado.app.core.host.pagemini.MiniState
import io.legado.app.core.host.pagemini.MiniStats
import io.legado.app.core.host.pagemini.PageminiHost

/**
 * 迷你页导览 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把当前页 / 总页 / 各章页数翻译成 core [PageminiHost] 位置映射；游标 0–1000 换算、
 * 章节刻度与越界钳制收口在 core，本桥只回读游标与刻度。
 *
 * 口径：nowMs 由事件入参携带，Host 不取系统时钟。
 */
class PageMiniBridge(
    private val host: PageminiHost = PageminiHost(),
) {

    /** 把页码与各章页数映射到迷你条位置。 */
    fun map(current: Int, total: Int, chapterPages: List<Int>, nowMs: Long): MiniState =
        host.dispatch(MiniEvent.Map(current = current, total = total, chapterPages = chapterPages, nowMs = nowMs))

    /** 映射途中报错；已有刻度保留不回滚。 */
    fun fail(reason: String): MiniState = host.dispatch(MiniEvent.Fail(reason))

    /** 复位到初始快照。 */
    fun reset(): MiniState = host.dispatch(MiniEvent.Reset)

    /** 当前迷你条快照只读视图。 */
    fun state(): MiniState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): MiniStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): MiniMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): MiniStats = host.stats
}
