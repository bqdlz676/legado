package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pagethumb.PagethumbEvent
import io.legado.app.core.host.pagethumb.PagethumbHost
import io.legado.app.core.host.pagethumb.PagethumbStats
import io.legado.app.core.host.pagethumb.ThumbMark
import io.legado.app.core.host.pagethumb.ThumbRole
import io.legado.app.core.host.pagethumb.ThumbStage
import io.legado.app.core.host.pagethumb.ThumbState

/**
 * 页缩略图 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把总页数 / 当前页 / 标记清单翻译成 core [PagethumbHost] 事件；
 * 越界钳制、标记去重、落页合法性收口在 core，本桥只回读缩略状态。
 */
class PageThumbBridge(
    private val host: PagethumbHost = PagethumbHost(),
) {

    /** 设定总页数；n < 0 由 core 拒绝。 */
    fun setTotal(n: Int): ThumbState = host.dispatch(PagethumbEvent.SetTotal(n))

    /** 移动到指定页；越界钳制。 */
    fun moveTo(page: Int): ThumbState = host.dispatch(PagethumbEvent.MoveTo(page))

    /** 一批标记数据就绪；重复页由 core 去重。 */
    fun dataReady(marks: List<ThumbMark>): ThumbState =
        host.dispatch(PagethumbEvent.DataReady(marks))

    /** 清空缩略状态。 */
    fun reset(): ThumbState = host.dispatch(PagethumbEvent.Reset)

    /** 当前缩略快照只读视图。 */
    fun state(): ThumbState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ThumbStage = host.stage

    /** 最近一次处置角色。 */
    fun lastMark(): ThumbRole = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): PagethumbStats = host.stats
}
