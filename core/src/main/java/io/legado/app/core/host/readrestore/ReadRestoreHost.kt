package io.legado.app.core.host.readrestore

import io.legado.app.core.host.readrestore.RestoreEvent
import io.legado.app.core.host.readrestore.RestoreMark
import io.legado.app.core.host.readrestore.RestoreStage
import io.legado.app.core.host.readrestore.RestoreState
import io.legado.app.core.host.readrestore.ReadRestoreStats
import io.legado.app.core.host.readrestore.Snapshot

/**
 * 重启恢复与撤销状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 撤销栈压弹、跨书清栈与未命中取回收口在本类，接线侧只能发事件不能就地改栈；
 * 适用条件：纯 JVM 调度层，不持有 UI / 平台类型，时间戳由调用方经 Snapshot.atMs 传入，本层不取系统时钟）。
 *
 * 迁移要点（对应派单 §4 判据）：
 * - [Save] 入栈，撤销栈深度上限 [MAX_DEPTH]；超限丢最旧一条并计 evicted；
 * - [Undo] 弹出栈顶成为 current；栈空只记 REJECTED，不崩；
 * - [SwitchBook] 只换 current，清空撤销栈（跨书撤销无意义），计 cleared；
 * - [Restore] 找不到该书 → current 置 null 并进 Empty，不抛异常；找到进 Ready；
 * - 同书同章同页连续 [Save] 只留最新一条（atMs 更新），计 deduped；
 * - 时间戳由调用方经 [Snapshot.atMs] 传入，本层不读系统时钟。
 */
class ReadRestoreHost {

    /** 当前恢复状态快照（不可变，外部只读）。 */
    var state: RestoreState = RestoreState(current = null, undoStack = emptyList(), undoDepth = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RestoreStage = RestoreStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RestoreMark = RestoreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadRestoreStats = ReadRestoreStats.Empty
        private set

    private var current: Snapshot? = null
    private val undoStack: MutableList<Snapshot> = mutableListOf()
    private var hasRecord: Boolean = false
    private var evictedAny: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RestoreEvent): RestoreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RestoreEvent.Save -> onSave(event.snapshot)
            is RestoreEvent.Restore -> onRestore(event.bookId)
            RestoreEvent.Undo -> onUndo()
            is RestoreEvent.SwitchBook -> onSwitchBook(event.bookId)
            is RestoreEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onSave(snapshot: Snapshot): RestoreState {
        if (snapshot.bookId.isBlank()) {
            lastMark = RestoreMark.REJECTED
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        val cur = current
        if (cur != null && sameSpot(cur, snapshot)) {
            // 同位置连续保存：只更新时间戳，不重复入栈。
            current = snapshot
            lastMark = RestoreMark.DEDUPED
            stats = stats.copy(dedupedCount = stats.dedupedCount + 1)
            refreshState()
            return state
        }
        if (cur != null) {
            undoStack.add(cur)
            if (undoStack.size > MAX_DEPTH) {
                undoStack.removeAt(0)
                evictedAny = true
                stats = stats.copy(evictedCount = stats.evictedCount + 1)
            }
        }
        current = snapshot
        hasRecord = true
        lastMark = RestoreMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = if (evictedAny) RestoreStage.Degraded else RestoreStage.Ready
        refreshState()
        return state
    }

    private fun onRestore(bookId: String): RestoreState {
        if (bookId.isBlank()) {
            lastMark = RestoreMark.REJECTED
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        val stackHit = undoStack.indexOfLast { it.bookId == bookId }
        val match = when {
            stackHit >= 0 -> undoStack.removeAt(stackHit)
            current?.bookId == bookId -> current
            else -> null
        }
        if (match == null) {
            current = null
            stage = RestoreStage.Empty
            lastMark = RestoreMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshState()
            return state
        }
        current = match
        hasRecord = true
        lastMark = RestoreMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = if (evictedAny) RestoreStage.Degraded else RestoreStage.Ready
        refreshState()
        return state
    }

    private fun onUndo(): RestoreState {
        if (undoStack.isEmpty()) {
            lastMark = RestoreMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        current = undoStack.removeAt(undoStack.lastIndex)
        lastMark = RestoreMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshState()
        return state
    }

    private fun onSwitchBook(bookId: String): RestoreState {
        val match = when (val stackHit = undoStack.indexOfLast { it.bookId == bookId }) {
            -1 -> if (current?.bookId == bookId) current else null
            else -> undoStack.removeAt(stackHit)
        }
        // 跨书撤销无意义：无论是否命中，撤销栈一律清空。
        undoStack.clear()
        current = match
        lastMark = RestoreMark.CLEARED
        stats = stats.copy(clearedCount = stats.clearedCount + 1)
        stage = if (current == null) RestoreStage.Empty else RestoreStage.Ready
        refreshState()
        return state
    }

    private fun onDataMissing(reason: String): RestoreState {
        this.reason = reason
        stage = if (hasRecord) RestoreStage.Failed else RestoreStage.Empty
        lastMark = RestoreMark.PLAIN
        return state
    }

    private fun sameSpot(a: Snapshot, b: Snapshot): Boolean =
        a.bookId == b.bookId && a.chapterIndex == b.chapterIndex && a.pageInChapter == b.pageInChapter

    private fun refreshState() {
        state = RestoreState(
            current = current,
            undoStack = undoStack.toList(),
            undoDepth = undoStack.size,
        )
    }

    companion object {
        /** 撤销栈深度上限；超限丢最旧一条。 */
        const val MAX_DEPTH: Int = 20
    }
}
