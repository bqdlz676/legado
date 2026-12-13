package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.bookseal.BooksealEvent
import io.legado.app.core.host.bookseal.BooksealHost
import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.core.host.bookseal.BooksealState
import io.legado.app.core.host.bookseal.BooksealStats

/**
 * 藏书印 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把书封绘制宿主的调用面翻译成 core [BooksealHost] 事件；印面钳制、残缺判定、
 * 落印拒入、锚点归位与四态迁移规则全部收口在 core，本桥不重复实现第二份。
 *
 * 持有方式：桥实例由宿主持有；Host 为桥内部私有字段，构造缝可在测试替换。事件单向流进
 * [host.dispatch]，快照经只读访问器回读，宿主不直接改 Host 内部表。
 *
 * 确定性口径：同一组入参经桥推进两次，快照与处置标记一致；桥内不取系统时钟、不建随机源。
 */
class BooksealBridge(
    private val host: BooksealHost = BooksealHost(),
) {

    /** 上报印面边长（mm）；越界钳到 [8, 40]，<12mm 自动置残缺。 */
    fun setSize(mm: Float): BooksealState =
        host.dispatch(BooksealEvent.SetSize(mm))

    /** 上报泥色；白名单外回落「朱砂」并计 invalid。 */
    fun setInk(kind: String): BooksealState =
        host.dispatch(BooksealEvent.SetInk(kind))

    /** 落印；未设尺寸被拒，计 rejected。 */
    fun stamp(): BooksealState =
        host.dispatch(BooksealEvent.Stamp)

    /** 复位到未落印空态；累计统计不清零。 */
    fun reset(): BooksealState =
        host.dispatch(BooksealEvent.Reset)

    /** 当前印面只读快照。 */
    fun snapshot(): BooksealState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): BooksealStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): BooksealRole = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): BooksealStats = host.stats
}
