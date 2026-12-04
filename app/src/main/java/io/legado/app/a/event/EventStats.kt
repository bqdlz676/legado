package io.legado.app.a.event

/**
 * 事件画像只读快照。
 *
 * @param total 累计收到事件总数
 * @param unconsumed 未消费（仍在队）事件数，不会出现负值
 * @param byType 按事件类型计数，键为类型简单名
 */
data class EventStats(
    val total: Long,
    val unconsumed: Long,
    val byType: Map<String, Long>,
) {
    companion object {
        /** 空基线：计数全零，类型表为空。 */
        val Empty: EventStats = EventStats(0, 0, emptyMap())
    }
}

/**
 * 事件计数累加器：上报事件与是否入队，快照冻结一帧。
 *
 * 为什么入队与消费分两个入口：控制事件即刻消费、输入事件先入队，
 * 到达时机不同；合在一个入口会强迫上层先凑齐消费结果再上报。
 */
class EventStatsRecorder {

    private var total = 0L
    private var pending = 0L
    private val byType = LinkedHashMap<String, Long>()

    /** 上报一次收到的事件；[enqueued] 为 true 表示进入待处理队列。 */
    fun record(event: UiEvent, enqueued: Boolean) {
        total++
        if (enqueued) pending++
        byType[typeName(event)] = (byType[typeName(event)] ?: 0L) + 1L
    }

    /** 上报一次出队消费；空栈兜底不扣成负值。 */
    fun consume() {
        pending = pending.coerceAtLeast(1L) - 1L
    }

    /** 取只读快照；类型表复制一帧。 */
    fun snapshot(): EventStats = EventStats(total, pending, LinkedHashMap(byType))

    private fun typeName(event: UiEvent): String = when (event) {
        is UiEvent.Input -> "Input"
        UiEvent.Refresh -> "Refresh"
        UiEvent.Retry -> "Retry"
        UiEvent.Dismiss -> "Dismiss"
        UiEvent.Load -> "Load"
    }
}
