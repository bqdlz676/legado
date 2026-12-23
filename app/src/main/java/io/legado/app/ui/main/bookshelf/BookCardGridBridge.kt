package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.bookcardgrid.BookCardGridHost
import io.legado.app.core.host.bookcardgrid.BookCardGridStats
import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.bookcardgrid.GridEvent
import io.legado.app.core.host.bookcardgrid.GridMark
import io.legado.app.core.host.bookcardgrid.GridStage
import io.legado.app.core.host.bookcardgrid.GridState

/**
 * 书架卡片网格 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把壳层调用面翻译成 core [BookCardGridHost] 事件；列数推导、行数推导、进度钳制、
 * 空标题 / 空作者判定、四态迁移规则全部收口在 core，本桥不重复实现第二份。
 * 兜底文案口径 core 侧硬编码（「未知书名」/「佚名」），壳层既有文案映射暂留门面，
 * 见接线报告缺口节。
 *
 * 持有方式：桥实例由壳层持有；Host 为桥内部私有字段，构造缝可在测试替换。事件单向流进
 * [host.dispatch]，快照经只读访问器回读，壳层不直接改 Host 内部表。
 */
class BookCardGridBridge(
    private val host: BookCardGridHost = BookCardGridHost(),
) {

    /** 上报一批卡片条目；空表进 Empty；进度越界钳到 [0,100]。 */
    fun dataReady(items: List<CardItem>): GridState =
        host.dispatch(GridEvent.DataReady(items))

    /** 数据缺失：保留已有项，进 Failed。 */
    fun dataMissing(reason: String): GridState =
        host.dispatch(GridEvent.DataMissing(reason))

    /** 切换卡片档位，重排列数与行数。 */
    fun setSize(size: CardSize): GridState =
        host.dispatch(GridEvent.SetSize(size))

    /** 上报控件宽度（dp），等比重算列数；宽度 ≤0 拒收。 */
    fun resize(widthDp: Int): GridState =
        host.dispatch(GridEvent.Resize(widthDp))

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): GridState = host.dispatch(GridEvent.Reset)

    /** 当前网格只读快照。 */
    fun snapshot(): GridState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): GridStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): GridMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): BookCardGridStats = host.stats

    /** 展示侧标题解析：空值走 core 兜底文案。 */
    fun displayTitle(item: CardItem): String = host.displayTitle(item)

    /** 展示侧作者解析：空值走 core 兜底文案。 */
    fun displayAuthor(item: CardItem): String = host.displayAuthor(item)
}
