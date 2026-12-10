package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.fontlistpane.FontItem
import io.legado.app.core.host.fontlistpane.FontListPaneEvent
import io.legado.app.core.host.fontlistpane.FontListPaneHost
import io.legado.app.core.host.fontlistpane.FontListPaneMark
import io.legado.app.core.host.fontlistpane.FontListPaneStage
import io.legado.app.core.host.fontlistpane.FontListPaneStats
import io.legado.app.core.host.fontlistpane.FontListState

/**
 * 字体列表 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把字体清单 / 筛选词 / 单选 / 缺失标记翻译成 core [FontListPaneHost] 事件；
 * 大小写不敏感筛选、单选独占、缺失剔除、非法尺寸归一规则收口在 core。
 */
class FontListPaneBridge(
    private val host: FontListPaneHost = FontListPaneHost(),
) {

    /** 一次性载入字体列表；尺寸非法值由 core 归一。 */
    fun dataReady(list: List<FontItem>): FontListState =
        host.dispatch(FontListPaneEvent.DataReady(list))

    /** 设置筛选词；空串不过滤。 */
    fun setFilter(text: String): FontListState = host.dispatch(FontListPaneEvent.SetFilter(text))

    /** 选中指定家族（单选独占）；不存在由 core 拒绝。 */
    fun select(family: String): FontListState = host.dispatch(FontListPaneEvent.Select(family))

    /** 把一批家族标记为缺失。 */
    fun markMissing(list: List<String>): FontListState =
        host.dispatch(FontListPaneEvent.MarkMissing(list))

    /** 清空字体列表与筛选状态。 */
    fun reset(): FontListState = host.dispatch(FontListPaneEvent.Reset)

    /** 当前列表快照只读视图。 */
    fun state(): FontListState = host.state

    /** 按当前筛选词与缺失标记算出的可见条目。 */
    fun visibleItems(): List<FontItem> = host.visibleItems()

    /** 宿主显式状态枚举。 */
    fun stage(): FontListPaneStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): FontListPaneMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): FontListPaneStats = host.stats
}
