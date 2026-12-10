package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.chapterpreview.ChapterPreviewEvent
import io.legado.app.core.host.chapterpreview.ChapterPreviewHost
import io.legado.app.core.host.chapterpreview.ChapterPreviewMark
import io.legado.app.core.host.chapterpreview.ChapterPreviewStage
import io.legado.app.core.host.chapterpreview.ChapterPreviewStats
import io.legado.app.core.host.chapterpreview.PreviewEntry
import io.legado.app.core.host.chapterpreview.PreviewState

/**
 * 章节预览 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把条目清单 / 选中 / 前后移翻译成 core [ChapterPreviewHost] 事件；
 * 去重排序、越界拒选、首尾 noop、空白兜底填充等规则收口在 core，本桥只回读快照。
 */
class ChapterPreviewBridge(
    private val host: ChapterPreviewHost = ChapterPreviewHost(),
) {

    /** 一批章节数据就绪；Host 负责去重、排序与兜底填充。 */
    fun dataReady(list: List<PreviewEntry>): PreviewState =
        host.dispatch(ChapterPreviewEvent.DataReady(list))

    /** 选中指定 index；越界由 core 拒绝。 */
    fun select(index: Int): PreviewState = host.dispatch(ChapterPreviewEvent.Select(index))

    /** 移到下一条；末尾不动。 */
    fun next(): PreviewState = host.dispatch(ChapterPreviewEvent.Next)

    /** 移到上一条；头部不动。 */
    fun prev(): PreviewState = host.dispatch(ChapterPreviewEvent.Prev)

    /** 清空条目与选中项。 */
    fun reset(): PreviewState = host.dispatch(ChapterPreviewEvent.Reset)

    /** 当前预览快照只读视图。 */
    fun state(): PreviewState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ChapterPreviewStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): ChapterPreviewMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ChapterPreviewStats = host.stats
}
