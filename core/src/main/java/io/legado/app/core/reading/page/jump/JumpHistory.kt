package io.legado.app.core.reading.page.jump

import io.legado.app.core.reading.page.pos.ReadAnchor

/**
 * 跳转历史：后退栈 + 前进栈，容量入参。
 *
 * 〔入栈口径〕
 * - 相邻重复不入栈：新锚等于后退栈顶时丢弃，避免点按抖动刷历史。
 * - 超容量丢最旧：后退栈满后移除栈底（最早一步）。
 * - 新锚入栈清空前进栈：走上新分支后，旧 redo 路径作废。
 * - 非法锚不入栈；容量 `≤0` 时历史禁用，入栈 / 回退均为空操作。
 */
class JumpHistory(private val capacity: Int) {

    private val back = ArrayDeque<ReadAnchor>()
    private val forward = ArrayDeque<ReadAnchor>()

    /** 记录一步跳转；相邻重复、非法锚、零容量均不入栈。 */
    fun push(anchor: ReadAnchor) {
        if (!anchor.isValid || capacity <= 0) return
        if (back.lastOrNull() == anchor) return
        forward.clear()
        back.addLast(anchor)
        while (back.size > capacity) back.removeFirst()
    }

    fun canUndo(): Boolean = back.isNotEmpty()

    /** 后退一步：把当前顶锚挪进前进栈，返回新的栈顶（上一步位置）；空栈返 null。 */
    fun undo(): ReadAnchor? {
        val current = back.removeLastOrNull() ?: return null
        forward.addLast(current)
        return back.lastOrNull()
    }

    fun canRedo(): Boolean = forward.isNotEmpty()

    /** 前进一步：把前进栈顶锚挪回后退栈并返回；空栈返 null。 */
    fun redo(): ReadAnchor? {
        val next = forward.removeLastOrNull() ?: return null
        back.addLast(next)
        return next
    }

    /** 后退栈当前步数（测试 / 诊断用）。 */
    fun size(): Int = back.size
}
