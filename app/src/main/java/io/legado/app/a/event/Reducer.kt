package io.legado.app.a.event

/**
 * 待处理事件队列（不可变帧）。
 *
 * @param pending 尚未消费的事件，按到达顺序排列
 */
data class EventQueue(val pending: List<UiEvent> = emptyList()) {

    /** 未消费事件数。 */
    val pendingCount: Int get() = pending.size

    /** 栈顶待处理事件；空栈为 null，不抛。 */
    fun peek(): UiEvent? = pending.lastOrNull()
}

/**
 * 事件归约器：纯函数 reduce(state, event) -> state。
 *
 * 归约口径：
 * - [UiEvent.Input] 入队尾；
 * - [UiEvent.Dismiss] 弹出队顶；空栈驳回为原态，不抛异常；
 * - Refresh / Retry / Load 为即刻消费的控制事件，不入队、不改队列。
 */
object Reducer {

    /** 把 [event] 归约进 [state]，返回新队列帧。 */
    fun reduce(state: EventQueue, event: UiEvent): EventQueue = when (event) {
        is UiEvent.Input -> EventQueue(state.pending + event)
        is UiEvent.Dismiss -> if (state.pending.isEmpty()) state
        else EventQueue(state.pending.dropLast(1))
        UiEvent.Refresh, UiEvent.Retry, UiEvent.Load -> state
    }
}
