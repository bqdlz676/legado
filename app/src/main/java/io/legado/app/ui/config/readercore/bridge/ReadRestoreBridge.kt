package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readrestore.ReadRestoreHost
import io.legado.app.core.host.readrestore.ReadRestoreStats
import io.legado.app.core.host.readrestore.RestoreEvent
import io.legado.app.core.host.readrestore.RestoreMark
import io.legado.app.core.host.readrestore.RestoreStage
import io.legado.app.core.host.readrestore.RestoreState
import io.legado.app.core.host.readrestore.Snapshot

/**
 * 阅读位置恢复 / 撤销 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把保存位置 / 取回 / 撤销 / 切书动作翻译成 core [ReadRestoreHost] 事件；
 * 撤销栈深度上限、同位置连续保存去重、跨书清栈、未命中取回等规则收口在 core，本桥只回读快照。
 *
 * 口径适配（桥层裁决，不改 core）：
 * - 时间戳由调用方经 [atMs] 传入，Host 不取系统时钟。
 * - 空白书号视为非法输入；未命中取回 current 置空进 Empty，不抛异常。
 * - 切书只换 current，撤销栈一律清空（跨书撤销无意义）。
 */
class ReadRestoreBridge(
    private val host: ReadRestoreHost = ReadRestoreHost(),
) {

    /** 保存一条当前位置快照；同位置连续保存只留最新一条。 */
    fun save(bookId: String, chapterIndex: Int, pageInChapter: Int, atMs: Long): RestoreState =
        host.dispatch(
            RestoreEvent.Save(
                Snapshot(bookId = bookId, chapterIndex = chapterIndex, pageInChapter = pageInChapter, atMs = atMs),
            ),
        )

    /** 取回指定书号的最近快照；找不到则 current 置空并进 Empty。 */
    fun restore(bookId: String): RestoreState = host.dispatch(RestoreEvent.Restore(bookId))

    /** 撤销上一次保存：弹出栈顶成为 current；栈空只记 REJECTED。 */
    fun undo(): RestoreState = host.dispatch(RestoreEvent.Undo)

    /** 切书：只换 current，清空撤销栈。 */
    fun switchBook(bookId: String): RestoreState = host.dispatch(RestoreEvent.SwitchBook(bookId))

    /** 数据源报缺 / 报错，携带原因。 */
    fun dataMissing(reason: String): RestoreState = host.dispatch(RestoreEvent.DataMissing(reason))

    /** 当前恢复状态只读快照。 */
    fun state(): RestoreState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): RestoreStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): RestoreMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadRestoreStats = host.stats
}
