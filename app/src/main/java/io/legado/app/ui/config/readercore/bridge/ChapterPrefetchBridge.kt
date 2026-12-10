package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.chapterprefetch.ChapterPrefetchHost
import io.legado.app.core.host.chapterprefetch.ChapterPrefetchStats
import io.legado.app.core.host.chapterprefetch.PrefetchEvent
import io.legado.app.core.host.chapterprefetch.PrefetchMark
import io.legado.app.core.host.chapterprefetch.PrefetchStage
import io.legado.app.core.host.chapterprefetch.PrefetchState

/**
 * 章节预取 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把设章 / 前后翻 / 加载回执 / 失败回执翻译成 core [ChapterPrefetchHost] 事件；
 * 窗口优先级、在飞上限、连续失败跳过、重复入队去重等规则收口在 core，本桥只回读快照。
 *
 * 口径：章节下标由事件入参携带；Host 不取系统时钟。
 */
class ChapterPrefetchBridge(
    private val host: ChapterPrefetchHost = ChapterPrefetchHost(),
) {

    /** 切到指定章并告知总章数；总章数非法由 core 判 Failed。 */
    fun setCenter(index: Int, chapterCount: Int): PrefetchState =
        host.dispatch(PrefetchEvent.SetCenter(index = index, chapterCount = chapterCount))

    /** 向后翻一章；未设章 / Failed 态被 core 拒绝。 */
    fun next(): PrefetchState = host.dispatch(PrefetchEvent.Next)

    /** 向前翻一章；未设章 / Failed 态被 core 拒绝。 */
    fun prev(): PrefetchState = host.dispatch(PrefetchEvent.Prev)

    /** 某章加载成功回执。 */
    fun loaded(index: Int): PrefetchState = host.dispatch(PrefetchEvent.Loaded(index))

    /** 某章加载失败回执；连续失败达阈值由 core 永久跳过。 */
    fun failed(index: Int): PrefetchState = host.dispatch(PrefetchEvent.Failed(index))

    /** 清空运行态；累计统计不清零。 */
    fun reset(): PrefetchState = host.dispatch(PrefetchEvent.Reset)

    /** 当前预取快照只读视图。 */
    fun state(): PrefetchState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): PrefetchStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): PrefetchMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ChapterPrefetchStats = host.stats
}
