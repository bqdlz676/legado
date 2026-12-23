package io.legado.app.core.host.selectionmenu

import io.legado.app.core.host.selectionmenu.MenuAction
import io.legado.app.core.host.selectionmenu.MenuState
import io.legado.app.core.host.selectionmenu.Mark
import io.legado.app.core.host.selectionmenu.Selection
import io.legado.app.core.host.selectionmenu.SelectionEvent
import io.legado.app.core.host.selectionmenu.SelectionMenuStats
import io.legado.app.core.host.selectionmenu.SelectionStage

/**
 * 选词菜单状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [SelectionEvent]，依据本包冻结的迁移规则产出下一个 [MenuState] 与显式
 * [SelectionStage]。视觉侧不得就地改状态，只能发事件；规则全部收口在这里。
 *
 * 迁移要点（对应派单判据）：
 * - 判据 ①：选中文本首尾 trim；trim 后为空不显示菜单，计 rejected；
 * - 判据 ②：端点 start>end 自动交换，计 swapped；
 * - 判据 ③：选中矩形底边距顶小于 [FLIP_BELOW_PX] 时菜单朝下弹出，计 flipped；
 * - 判据 ④：[SetAvailable] 只能收窄不能扩；点了不在可用集合里的动作计 rejected；
 * - 判据 ⑤：指纹判同——同一段文本 + 同区间重复 Select 不重建菜单，计 dedup；
 * - 判据 ⑥：Ready 常规；Degraded 伴随交换或翻转；Empty 无选中；Failed 保留位。
 */
class SelectionMenuHost {

    /** 当前菜单快照（不可变，外部只读）。 */
    var state: MenuState = MenuState(null, visible = false, actions = emptyList())
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SelectionStage = SelectionStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Mark = Mark.PLAIN
        private set

    /** 当前可用动作集合；[SetAvailable] 只会把它交窄。 */
    var available: Set<MenuAction> = ALL_ACTIONS
        private set

    /** 本次选中是否触发了上下翻转。 */
    var flipped: Boolean = false
        private set

    /** 本次选中是否发生过端点交换。 */
    var swapped: Boolean = false
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SelectionMenuStats = SelectionMenuStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SelectionEvent): MenuState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SelectionEvent.Select -> onSelect(event.sel)
            SelectionEvent.Clear -> onClear()
            is SelectionEvent.TapAction -> onTap(event.action)
            is SelectionEvent.SetAvailable -> onSetAvailable(event.actions)
            SelectionEvent.Reset -> onReset()
        }
    }

    private fun onSelect(raw: Selection): MenuState {
        val trimmed = raw.text.trim()
        if (trimmed.isEmpty()) {
            // 判据 ①：空文本不显示菜单；菜单隐藏，既有选中片段保留不动。
            lastMark = Mark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = state.copy(visible = false)
            recomputeStage()
            return state
        }

        val swapped = raw.start > raw.end
        val start = if (swapped) raw.end else raw.start
        val end = if (swapped) raw.start else raw.end
        val normalized = Selection(text = trimmed, start = start, end = end, rectBottomPx = raw.rectBottomPx)

        // 判据 ⑤：指纹判同（文本 + 区间）；重复选中不重建菜单。
        val current = state.selection
        if (current != null && current.text == trimmed && current.start == start && current.end == end) {
            lastMark = Mark.DEDUP
            stats = stats.copy(dedupCount = stats.dedupCount + 1)
            return state
        }

        val flipped = normalized.rectBottomPx < FLIP_BELOW_PX
        if (swapped) {
            stats = stats.copy(swappedCount = stats.swappedCount + 1)
        }
        if (flipped) {
            stats = stats.copy(flippedCount = stats.flippedCount + 1)
        }
        this.swapped = swapped
        this.flipped = flipped

        val actions = available.toList()
        state = MenuState(selection = normalized, visible = actions.isNotEmpty(), actions = actions)
        lastMark = when {
            swapped -> Mark.SWAPPED
            flipped -> Mark.FLIPPED
            else -> Mark.PLAIN
        }
        recomputeStage()
        return state
    }

    private fun onClear(): MenuState {
        state = MenuState(selection = null, visible = false, actions = emptyList())
        flipped = false
        swapped = false
        lastMark = Mark.PLAIN
        recomputeStage()
        return state
    }

    private fun onTap(action: MenuAction): MenuState {
        // 判据 ④：不在可用集合里的动作一律拒绝，菜单与选中不变。
        if (action !in available) {
            lastMark = Mark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        lastMark = Mark.PLAIN
        return state
    }

    private fun onSetAvailable(actions: List<MenuAction>): MenuState {
        // 判据 ④：只能收窄——新可用集 = 现有集 ∩ 传入集；传入集之外的动作不会被扩回来。
        val narrowed = available.intersect(actions.toSet())
        available = narrowed
        val nextActions = narrowed.toList()
        state = if (state.selection != null) {
            state.copy(actions = nextActions, visible = nextActions.isNotEmpty())
        } else {
            state.copy(actions = nextActions)
        }
        lastMark = Mark.PLAIN
        return state
    }

    private fun onReset(): MenuState {
        available = ALL_ACTIONS
        state = MenuState(selection = null, visible = false, actions = emptyList())
        flipped = false
        swapped = false
        lastMark = Mark.PLAIN
        recomputeStage()
        return state
    }

    /** 按当前选中与交换 / 翻转标记落四态；统计累计值不在复位时清零。 */
    private fun recomputeStage() {
        stage = when {
            state.selection == null -> SelectionStage.Empty
            swapped || flipped -> SelectionStage.Degraded
            else -> SelectionStage.Ready
        }
    }

    companion object {
        /** 判据 ③：上方空间不足的像素阈值，小于该值菜单朝下弹出。 */
        const val FLIP_BELOW_PX: Int = 120

        /** 初始可用动作全集；[SetAvailable] 不可越过它扩回。 */
        val ALL_ACTIONS: Set<MenuAction> = MenuAction.values().toSet()
    }
}
