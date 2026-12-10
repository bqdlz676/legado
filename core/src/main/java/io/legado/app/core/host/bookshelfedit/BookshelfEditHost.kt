package io.legado.app.core.host.bookshelfedit

import io.legado.app.core.host.bookshelfedit.BookshelfEditStats
import io.legado.app.core.host.bookshelfedit.EditMark
import io.legado.app.core.host.bookshelfedit.EditMode
import io.legado.app.core.host.bookshelfedit.EditStage
import io.legado.app.core.host.bookshelfedit.EditState
import io.legado.app.core.host.bookshelfedit.ShelfRow
import io.legado.app.core.host.bookshelfedit.ShelfEditEvent

/**
 * 书架批量编辑迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - NONE 态下 [ShelfEditEvent.ToggleSelect] 被拒计 rejected；
 * - MOVE 态必须选择非空且 targetGroup 非空才能 Commit，否则 rejected 且保持 MOVE；
 * - 全选上限 [SELECT_ALL_LIMIT] 条，超出部分不选计 clamped；
 * - [ShelfEditEvent.ExitEdit] 清空选择并回 NONE；
 * - Commit 成功产出 moveOps（id → targetGroup）列表，清选择、回 NONE；
 * - Ready / Degraded（全选有截断）/ Empty（无可编辑项）/ Failed 显式落态。
 */
class BookshelfEditHost(rows: List<ShelfRow> = emptyList()) {

    /** 书架行表（构造时注入，纯数据）。 */
    private val rows: List<ShelfRow> = rows.toList()

    /** 当前编辑状态（不可变，外部只读）。 */
    var state: EditState = EditState(EditMode.NONE, emptySet(), null, emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: EditStage = if (rows.isEmpty()) EditStage.Empty else EditStage.Ready
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EditMark = EditMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookshelfEditStats = BookshelfEditStats.Empty
        private set

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部选择，模式与提交条件口径只此一处。 */
    fun dispatch(event: ShelfEditEvent): EditState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfEditEvent.EnterSelect -> onEnterSelect()
            is ShelfEditEvent.ToggleSelect -> onToggleSelect(event.id)
            is ShelfEditEvent.SelectAll -> onSelectAll()
            is ShelfEditEvent.ClearSelect -> onClearSelect()
            is ShelfEditEvent.BeginMove -> onBeginMove(event.groupId)
            is ShelfEditEvent.CommitMove -> onCommitMove()
            is ShelfEditEvent.ExitEdit -> onExitEdit()
        }
    }

    private fun onEnterSelect(): EditState {
        if (rows.isEmpty()) {
            reject("EMPTY_SHELF", "enter select on empty shelf")
            return state
        }
        state = state.copy(mode = EditMode.SELECT)
        lastMark = EditMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onToggleSelect(id: String): EditState {
        if (state.mode == EditMode.NONE) {
            reject("NOT_EDITING", "toggle in none mode")
            return state
        }
        if (rows.none { it.id == id }) {
            reject("UNKNOWN_ROW", "toggle unknown row")
            return state
        }
        val next = state.selected.toMutableSet()
        if (next.contains(id)) next.remove(id) else next.add(id)
        state = state.copy(selected = next)
        lastMark = EditMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onSelectAll(): EditState {
        if (state.mode == EditMode.NONE) {
            reject("NOT_EDITING", "select all in none mode")
            return state
        }
        val capped = rows.take(SELECT_ALL_LIMIT).map { it.id }.toSet()
        val overflow = rows.size - capped.size
        if (overflow > 0) {
            stats = stats.copy(clampedCount = stats.clampedCount + overflow)
        }
        state = state.copy(selected = capped)
        lastMark = if (overflow > 0) EditMark.CLAMPED else EditMark.PLAIN
        lastHint = null
        reason = null
        refreshStage()
        return state
    }

    private fun onClearSelect(): EditState {
        state = state.copy(selected = emptySet())
        lastMark = EditMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onBeginMove(groupId: String): EditState {
        if (state.mode != EditMode.SELECT) {
            reject("BAD_MODE", "begin move outside select mode")
            return state
        }
        if (state.selected.isEmpty()) {
            reject("EMPTY_SELECTION", "begin move without selection")
            return state
        }
        if (groupId.isBlank()) {
            reject("BAD_GROUP", "blank target group")
            return state
        }
        state = state.copy(targetGroup = groupId, mode = EditMode.MOVE)
        lastMark = EditMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onCommitMove(): EditState {
        if (state.mode != EditMode.MOVE) {
            reject("BAD_MODE", "commit outside move mode")
            return state
        }
        if (state.selected.isEmpty()) {
            reject("EMPTY_SELECTION", "commit without selection")
            return state
        }
        val target = state.targetGroup
        if (target.isNullOrBlank()) {
            reject("BAD_GROUP", "blank target group")
            return state
        }
        val ops = state.selected.map { it to target }
        state = EditState(
            mode = EditMode.NONE,
            selected = emptySet(),
            targetGroup = null,
            moveOps = ops,
        )
        lastMark = EditMark.PLAIN
        lastHint = "MOVED"
        reason = null
        refreshStage()
        return state
    }

    private fun onExitEdit(): EditState {
        state = state.copy(mode = EditMode.NONE, selected = emptySet(), targetGroup = null)
        lastMark = EditMark.PLAIN
        lastHint = null
        reason = null
        refreshStage()
        return state
    }

    private fun reject(hint: String, why: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = EditMark.REJECTED
        lastHint = hint
        reason = why
    }

    private fun refreshStage() {
        if (stage == EditStage.Failed) return
        stage = when {
            rows.isEmpty() -> EditStage.Empty
            stats.clampedCount > 0 -> EditStage.Degraded
            else -> EditStage.Ready
        }
    }

    companion object {
        /** 全选条数上限；超出部分不选。 */
        const val SELECT_ALL_LIMIT: Int = 500
    }
}
