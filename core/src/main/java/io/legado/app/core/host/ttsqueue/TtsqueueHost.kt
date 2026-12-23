package io.legado.app.core.host.ttsqueue

import io.legado.app.core.host.ttsqueue.QueueEvent
import io.legado.app.core.host.ttsqueue.QueueItem
import io.legado.app.core.host.ttsqueue.QueueMark
import io.legado.app.core.host.ttsqueue.QueueStage
import io.legado.app.core.host.ttsqueue.QueueState

/**
 * 朗读队列状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 队内按章下标与章内偏移升序；打断挂起当前条目，恢复回到挂起条目；跨章出队记 ADVANCED。
 */
class TtsqueueHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: QueueState = QueueState(
        items = emptyList(),
        current = null,
        held = null,
        interrupted = false,
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: QueueStage = QueueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: QueueMark = QueueMark.EMPTY
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtsqueueStats = TtsqueueStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: QueueEvent): QueueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is QueueEvent.Enqueue -> onEnqueue(event.item)
            is QueueEvent.Next -> onNext(event.nowMs)
            is QueueEvent.Interrupt -> onInterrupt(event.nowMs)
            is QueueEvent.Resume -> onResume(event.nowMs)
            QueueEvent.Reset -> onReset()
        }
    }

    private fun onEnqueue(item: QueueItem): QueueState {
        if (item.itemId.isBlank() || item.text.isBlank() ||
            item.chapterIndex < 0 || item.offset < 0
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = QueueMark.INVALID
            lastHint = "invalid-item"
            stage = QueueStage.Failed
            reason = "item id, text must be non-blank and index, offset non-negative"
            return state
        }
        val occupied = state.items.any { it.itemId == item.itemId } ||
            state.current?.itemId == item.itemId ||
            state.held?.itemId == item.itemId
        if (occupied) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = QueueMark.INVALID
            lastHint = "duplicate-id"
            stage = QueueStage.Failed
            reason = "item id already queued"
            return state
        }
        val merged = (state.items + item).sortedWith(
            compareBy({ it.chapterIndex }, { it.offset }),
        )
        state = state.copy(items = merged, loaded = true)
        reason = null
        lastMark = QueueMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onNext(nowMs: Long): QueueState {
        if (state.items.isEmpty()) {
            lastMark = QueueMark.EMPTY
            lastHint = "queue-empty"
            state = state.copy(lastEventMs = nowMs)
            refreshStage()
            return state
        }
        val head = state.items.first()
        val remaining = state.items.drop(1)
        val previous = state.current
        val advanced = previous != null && head.chapterIndex > previous.chapterIndex
        if (previous != null) {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
        }
        state = state.copy(
            items = remaining,
            current = head,
            held = null,
            interrupted = false,
            lastEventMs = nowMs,
        )
        reason = null
        lastMark = if (advanced) QueueMark.ADVANCED else QueueMark.NEXT
        lastHint = if (advanced) "advanced-next-chapter" else null
        refreshStage()
        return state
    }

    private fun onInterrupt(nowMs: Long): QueueState {
        val current = state.current
        if (current == null) {
            lastMark = QueueMark.EMPTY
            lastHint = "no-current"
            state = state.copy(lastEventMs = nowMs)
            refreshStage()
            return state
        }
        state = state.copy(held = current, interrupted = true, lastEventMs = nowMs)
        stats = stats.copy(interruptedCount = stats.interruptedCount + 1)
        reason = null
        lastMark = QueueMark.INTERRUPTED
        lastHint = "held-current"
        refreshStage()
        return state
    }

    private fun onResume(nowMs: Long): QueueState {
        val held = state.held
        if (!state.interrupted || held == null) {
            lastMark = QueueMark.EMPTY
            lastHint = "nothing-held"
            state = state.copy(lastEventMs = nowMs)
            refreshStage()
            return state
        }
        state = state.copy(current = held, held = null, interrupted = false, lastEventMs = nowMs)
        stats = stats.copy(resumedCount = stats.resumedCount + 1)
        reason = null
        lastMark = QueueMark.RESUMED
        lastHint = null
        refreshStage()
        return state
    }

    private fun onReset(): QueueState {
        state = QueueState(
            items = emptyList(),
            current = null,
            held = null,
            interrupted = false,
            loaded = false,
            lastEventMs = 0L,
        )
        stage = QueueStage.Empty
        reason = null
        lastMark = QueueMark.EMPTY
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == QueueStage.Failed) return
        stage = when {
            !state.loaded -> QueueStage.Empty
            state.items.isEmpty() && state.current == null -> QueueStage.Empty
            stats.interruptedCount > 0 -> QueueStage.Degraded
            else -> QueueStage.Ready
        }
    }
}
