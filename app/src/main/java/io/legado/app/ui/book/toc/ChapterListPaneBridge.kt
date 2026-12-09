package io.legado.app.ui.book.toc

import io.legado.app.core.host.chapterlistpane.ChapterListPaneHost
import io.legado.app.core.host.chapterlistpane.ChapterListPaneStats
import io.legado.app.core.host.chapterlistpane.ChapterRow
import io.legado.app.core.host.chapterlistpane.PaneEvent
import io.legado.app.core.host.chapterlistpane.PaneMark
import io.legado.app.core.host.chapterlistpane.PaneStage
import io.legado.app.core.host.chapterlistpane.PaneState

/**
 * 章节列表面板 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把适配器调用面翻译成 core [ChapterListPaneHost] 事件；越界驳回、READ 让位 CURRENT、
 * 倒序展示、重复已读幂等、四态迁移规则全部收口在 core。本桥只做事件翻译与行 / 态映射，
 * 不就地改 Host 内部表。
 *
 * 持有方式：桥实例由适配器持有；Host 为桥内部私有字段，构造缝可在测试替换。
 */
class ChapterListPaneBridge(
    private val host: ChapterListPaneHost = ChapterListPaneHost(),
) {

    /** 目录数据就绪：完整行列表；空表进 Empty。 */
    fun dataReady(rows: List<ChapterRow>): PaneState = host.dispatch(PaneEvent.DataReady(rows))

    /** 目录数据缺失：保留既有数据，进 Failed。 */
    fun dataMissing(reason: String): PaneState = host.dispatch(PaneEvent.DataMissing(reason))

    /** 跳转到指定章节索引；越界被拒，选中索引不动。 */
    fun jump(index: Int): PaneState = host.dispatch(PaneEvent.Jump(index))

    /** 切换正序 / 倒序展示；只影响展示顺序，不改 index 语义。 */
    fun setReversed(on: Boolean): PaneState = host.dispatch(PaneEvent.SetReversed(on))

    /** 把指定行标记为已读；重复标记幂等。 */
    fun markRead(index: Int): PaneState = host.dispatch(PaneEvent.MarkRead(index))

    /** 复位到空面板初始快照；累计统计不清零。 */
    fun reset(): PaneState = host.dispatch(PaneEvent.Reset)

    /** 当前展示行（倒序时按展示序返回）。 */
    fun displayRows(): List<ChapterRow> = host.displayRows()

    /** 当前面板只读快照。 */
    fun state(): PaneState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): PaneStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): PaneMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ChapterListPaneStats = host.stats
}
