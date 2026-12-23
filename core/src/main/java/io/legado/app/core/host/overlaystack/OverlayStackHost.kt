package io.legado.app.core.host.overlaystack

import io.legado.app.core.host.overlaystack.Overlay
import io.legado.app.core.host.overlaystack.OverlayKind
import io.legado.app.core.host.overlaystack.StackEvent
import io.legado.app.core.host.overlaystack.StackMark
import io.legado.app.core.host.overlaystack.StackStage
import io.legado.app.core.host.overlaystack.StackState
import io.legado.app.core.host.overlaystack.OverlayStackStats

/**
 * 浮层栈状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §3 判据）：
 * - 同 id 重复 Push 只置顶不新增；
 * - TOAST 非阻断，不入栈，其 Push / Pop 对栈无影响；
 * - 栈深上限 [STACK_CAP]，超限拒绝新推入；
 * - BackPressed 只关栈顶且 dismissible 的；栈顶不可关闭则 consumed=false 且栈不变；
 * - ScrimTap(id) 仅当 id 为栈顶、scrim=true、dismissible=true 时关闭，否则穿透；
 * - PopTo(id) 关闭该层之上所有可关闭层；途中遇不可关闭层停止且 consumed=false；
 * - Degraded：栈顶不可关闭，返回键无法退出；DataMissing 落 Failed。
 */
class OverlayStackHost {

    /** 当前栈快照（不可变，外部只读）。下标 0 为栈底，末位为栈顶。 */
    var state: StackState = StackState(stack = emptyList())
        private set

    /** 宿主显式状态：Ready / Empty / Degraded / Failed。 */
    var stage: StackStage = StackStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StackMark = StackMark.PLAIN
        private set

    /** 最近一次 BackPressed / ScrimTap / PopTo 是否被消费。 */
    var lastConsumed: Boolean = false
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OverlayStackStats = OverlayStackStats.Empty
        private set

    private val stack: MutableList<Overlay> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StackEvent): StackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastConsumed = false
        return when (event) {
            is StackEvent.Push -> onPush(event.overlay)
            StackEvent.Pop -> onPop()
            is StackEvent.PopTo -> onPopTo(event.id)
            StackEvent.BackPressed -> onBackPressed()
            is StackEvent.ScrimTap -> onScrimTap(event.id)
            StackEvent.DismissAll -> onDismissAll()
            is StackEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onPush(overlay: Overlay): StackState {
        if (stage == StackStage.Failed) {
            lastMark = StackMark.INVALID
            return refresh()
        }
        if (overlay.kind == OverlayKind.TOAST) {
            // TOAST 非阻断：旁路计数，栈与其他浮层一律不动。
            stats = stats.copy(bypassedCount = stats.bypassedCount + 1)
            lastMark = StackMark.BYPASSED
            return refresh()
        }
        val existing = stack.indexOfFirst { it.id == overlay.id }
        if (existing >= 0) {
            stack.removeAt(existing)
            stack.add(overlay)
            stats = stats.copy(reorderedCount = stats.reorderedCount + 1)
            lastMark = StackMark.REORDERED
            resolveStage()
            return refresh()
        }
        if (stack.size >= STACK_CAP) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = StackMark.REJECTED
            return refresh()
        }
        stack.add(overlay)
        lastMark = StackMark.PLAIN
        resolveStage()
        return refresh()
    }

    private fun onPop(): StackState {
        if (stack.isEmpty()) {
            lastMark = StackMark.INVALID
            return refresh()
        }
        stack.removeAt(stack.size - 1)
        lastMark = StackMark.PLAIN
        resolveStage()
        return refresh()
    }

    private fun onPopTo(id: String): StackState {
        val target = stack.indexOfFirst { it.id == id }
        if (target < 0) {
            lastConsumed = false
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
            lastMark = StackMark.INVALID
            return refresh()
        }
        val removable = mutableListOf<Int>()
        var blocked = false
        var i = stack.size - 1
        while (i > target) {
            if (!stack[i].dismissible) {
                blocked = true
                break
            }
            removable.add(i)
            i--
        }
        removable.sortedDescending().forEach { stack.removeAt(it) }
        lastConsumed = !blocked
        if (blocked) {
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
            lastMark = StackMark.BLOCKED
        } else {
            lastMark = StackMark.CONSUMED
        }
        resolveStage()
        return refresh()
    }

    private fun onBackPressed(): StackState {
        val top = stack.lastOrNull()
        if (top == null) {
            lastMark = StackMark.INVALID
            return refresh()
        }
        if (top.dismissible) {
            stack.removeAt(stack.size - 1)
            lastConsumed = true
            lastMark = StackMark.CONSUMED
        } else {
            lastConsumed = false
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
            lastMark = StackMark.BLOCKED
        }
        resolveStage()
        return refresh()
    }

    private fun onScrimTap(id: String): StackState {
        val top = stack.lastOrNull()
        val hit = top != null && top.id == id && top.scrim && top.dismissible
        if (hit) {
            stack.removeAt(stack.size - 1)
            lastConsumed = true
            lastMark = StackMark.CONSUMED
        } else {
            lastConsumed = false
            lastMark = if (top == null) StackMark.INVALID else StackMark.BLOCKED
        }
        resolveStage()
        return refresh()
    }

    private fun onDismissAll(): StackState {
        stack.clear()
        lastMark = StackMark.PLAIN
        resolveStage()
        return refresh()
    }

    private fun onDataMissing(reason: String): StackState {
        this.reason = reason
        stage = StackStage.Failed
        lastMark = StackMark.PLAIN
        return refresh()
    }

    private fun resolveStage() {
        if (stage == StackStage.Failed) return
        val top = stack.lastOrNull()
        stage = when {
            stack.isEmpty() -> StackStage.Empty
            top != null && !top.dismissible -> StackStage.Degraded
            else -> StackStage.Ready
        }
    }

    private fun refresh(): StackState {
        state = StackState(stack = stack.toList())
        return state
    }

    private companion object {
        const val STACK_CAP = 5
    }
}
