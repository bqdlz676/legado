package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.selectionmenu.MenuAction
import io.legado.app.core.host.selectionmenu.MenuState
import io.legado.app.core.host.selectionmenu.Mark
import io.legado.app.core.host.selectionmenu.Selection
import io.legado.app.core.host.selectionmenu.SelectionEvent
import io.legado.app.core.host.selectionmenu.SelectionMenuHost
import io.legado.app.core.host.selectionmenu.SelectionMenuStats
import io.legado.app.core.host.selectionmenu.SelectionStage

/**
 * 选词菜单 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把长按选词的选中文段 / 动作点击 / 可用动作收窄翻译成 core [SelectionMenuHost]
 * 事件；首尾 trim、端点交换、上下翻转、指纹判同、可用集只收窄等规则收口在 core，
 * 本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - app 选词弹窗（`TextActionMenu`）的动作项映射到 core [MenuAction]：
 *   复制 → [MenuAction.COPY]；高亮 → [MenuAction.HIGHLIGHT]；批注 → [MenuAction.NOTE]；
 *   分享 → [MenuAction.SHARE]；搜索 → [MenuAction.SEARCH]。
 * - 选中矩形底边距视口顶的像素距离由壳层灌入；翻转阈值（120px）收口在 core。
 * - 空文本 / 不可用动作被 core 驳回时菜单保持隐藏；桥层不就地改 core 状态。
 */
class SelectionMenuBridge(
    private val host: SelectionMenuHost = SelectionMenuHost(),
) {

    /** 新的选中文段；trim 后为空由 core 驳回并隐藏菜单。 */
    fun select(text: String, start: Int, end: Int, rectBottomPx: Int): MenuState =
        host.dispatch(
            SelectionEvent.Select(Selection(text, start, end, rectBottomPx)),
        )

    /** 清除当前选中并收起菜单。 */
    fun clear(): MenuState = host.dispatch(SelectionEvent.Clear)

    /** 点击菜单动作项；不在可用集合里由 core 驳回。 */
    fun tap(action: MenuAction): MenuState = host.dispatch(SelectionEvent.TapAction(action))

    /** 收窄可用动作集合；只能收窄，不能把已移除动作扩回来。 */
    fun setAvailable(actions: List<MenuAction>): MenuState =
        host.dispatch(SelectionEvent.SetAvailable(actions))

    /** 回到初始空选状态，可用动作集合复位为全集。 */
    fun reset(): MenuState = host.dispatch(SelectionEvent.Reset)

    /** 当前菜单快照（选中片段 / 是否可见 / 当前可用动作有序列表）。 */
    fun state(): MenuState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): SelectionStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): Mark = host.lastMark

    /** 本次选中是否触发上下翻转。 */
    fun flipped(): Boolean = host.flipped

    /** 本次选中是否发生端点交换。 */
    fun swapped(): Boolean = host.swapped

    /** 累计统计只读快照。 */
    fun stats(): SelectionMenuStats = host.stats
}
