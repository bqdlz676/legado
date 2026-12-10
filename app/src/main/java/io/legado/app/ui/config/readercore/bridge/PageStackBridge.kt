package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pagestack.PagestackEvent
import io.legado.app.core.host.pagestack.PagestackHost
import io.legado.app.core.host.pagestack.PagestackMark
import io.legado.app.core.host.pagestack.PagestackStage
import io.legado.app.core.host.pagestack.PagestackState
import io.legado.app.core.host.pagestack.PagestackStats
import io.legado.app.core.host.pagestack.StackPage

/**
 * 页堆 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把页序列 / 新开 / 弹出翻译成 core [PagestackHost] 事件；栈位归并、空白标题兜底、
 * 超上限挤出最老、纵深钳制规则收口在 core，本桥只回读栈内页与纵深。
 */
class PageStackBridge(
    private val host: PagestackHost = PagestackHost(),
) {

    /** 载入一批页；同 slot 后到覆盖先到，空白标题兜底，超 6 页挤出最老。 */
    fun dataReady(pages: List<StackPage>): PagestackState =
        host.dispatch(PagestackEvent.DataReady(pages))

    /** 新开一页；空白标题兜底，超上限挤出最老。 */
    fun push(title: String): PagestackState = host.dispatch(PagestackEvent.Push(title))

    /** 弹出栈顶；空栈被拒。 */
    fun pop(): PagestackState = host.dispatch(PagestackEvent.Pop)

    /** 清空页堆。 */
    fun reset(): PagestackState = host.dispatch(PagestackEvent.Reset)

    /** 当前页堆快照只读视图。 */
    fun state(): PagestackState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): PagestackStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): PagestackMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): PagestackStats = host.stats
}
