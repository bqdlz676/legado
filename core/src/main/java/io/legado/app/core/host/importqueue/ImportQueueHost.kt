package io.legado.app.core.host.importqueue

import io.legado.app.core.host.importqueue.ImportQueueEvent
import io.legado.app.core.host.importqueue.ImportQueueStats
import io.legado.app.core.host.importqueue.ImportStage
import io.legado.app.core.host.importqueue.ImportState
import io.legado.app.core.host.importqueue.ImportStatus
import io.legado.app.core.host.importqueue.ImportTask
import io.legado.app.core.host.importqueue.ImportMark

/**
 * 导入队列状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：同 path 重复入队判 DUPLICATE 并计 dup，不新增任务；
 * - 判据②：同一时刻只有一个 RUNNING；[ImportQueueEvent.Start] 别的任务先把当前置回 QUEUED，计 preempted；
 * - 判据③：Finish / Fail / MarkDuplicate 只能作用于 runningId，否则 rejected；
 * - 判据④：doneCount / failCount / dupCount 严格等于对应状态条数，状态迁移只走一次；
 * - 判据⑤：队列全完成时 runningId = null；
 * - 判据⑥：Ready / Degraded(有 preempted) / Empty(队列空) / Failed。
 */
class ImportQueueHost {

    /** 队列内部行：任务 + 当前状态；私有嵌套类型，不外露。 */
    private class Row(
        val task: ImportTask,
        var status: ImportStatus,
    )

    /** 当前队列快照（不可变，外部只读）；快照每次现取不可变，防止内部队列被外部引用旁路修改。 */
    var state: ImportState = ImportState(
        tasks = emptyList(),
        runningId = null,
        doneCount = 0,
        failCount = 0,
        dupCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var stage: ImportStage = ImportStage.Empty
        private set

    /** 最近一次失败原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；随事件留痕，便于观测入队、抢占、收口与拒收走向。 */
    var lastMark: ImportMark = ImportMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ImportQueueStats = ImportQueueStats.Empty
        private set

    private val rows: MutableList<Row> = mutableListOf()
    private var runningId: String? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ImportQueueEvent): ImportState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ImportQueueEvent.Enqueue -> onEnqueue(event.tasks)
            is ImportQueueEvent.Start -> onStart(event.id)
            is ImportQueueEvent.Finish -> onFinish(event.id)
            is ImportQueueEvent.Fail -> onFail(event.id, event.reason)
            is ImportQueueEvent.MarkDuplicate -> onMarkDuplicate(event.id)
            ImportQueueEvent.Reset -> onReset()
        }
    }

    /** 判据①：同路径命中重复不入队；空标识 / 空路径计 invalid。 */
    private fun onEnqueue(tasks: List<ImportTask>): ImportState {
        var added = false
        for (task in tasks) {
            if (task.id.isBlank() || task.path.isBlank()) {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                lastMark = ImportMark.INVALID
                lastHint = "blank-identity"
                continue
            }
            val duplicated = rows.any { it.task.path == task.path }
            if (duplicated) {
                stats = stats.copy(duplicateCount = stats.duplicateCount + 1)
                lastMark = ImportMark.DUPLICATE
                lastHint = "duplicate-path"
                continue
            }
            rows.add(Row(task, ImportStatus.QUEUED))
            added = true
        }
        if (added && lastMark != ImportMark.DUPLICATE && lastMark != ImportMark.INVALID) {
            lastMark = ImportMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return snapshot()
    }

    /** 判据②：单运行槽；抢占把当前运行任务置回排队。 */
    private fun onStart(id: String): ImportState {
        if (id.isBlank()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ImportMark.INVALID
            lastHint = "blank-id"
            return snapshot()
        }
        val row = rows.find { it.task.id == id }
        if (row == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "unknown-id"
            return snapshot()
        }
        if (row.status == ImportStatus.RUNNING) {
            lastMark = ImportMark.PLAIN
            lastHint = "already-running"
            return snapshot()
        }
        val current = rows.find { it.status == ImportStatus.RUNNING }
        if (current != null && current != row) {
            current.status = ImportStatus.QUEUED
            stats = stats.copy(preemptedCount = stats.preemptedCount + 1)
            lastMark = ImportMark.PREEMPTED
            lastHint = "preempted"
        } else {
            lastMark = ImportMark.PLAIN
            lastHint = null
        }
        row.status = ImportStatus.RUNNING
        runningId = id
        refreshStage()
        return snapshot()
    }

    /** 判据③：收口只认 runningId；判据④：状态迁移只走一次。 */
    private fun onFinish(id: String): ImportState {
        if (runningId != id) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "finish-not-running"
            return snapshot()
        }
        val row = rows.find { it.task.id == id }
        if (row == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "finish-row-missing"
            return snapshot()
        }
        row.status = ImportStatus.DONE
        runningId = null
        lastMark = ImportMark.FINISHED
        lastHint = "finished"
        refreshStage()
        return snapshot()
    }

    /** 判据③：失败收口只认 runningId；失败行保留在队列中。 */
    private fun onFail(id: String, reason: String): ImportState {
        if (runningId != id) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "fail-not-running"
            return snapshot()
        }
        val row = rows.find { it.task.id == id }
        if (row == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "fail-row-missing"
            return snapshot()
        }
        row.status = ImportStatus.FAILED
        runningId = null
        this.reason = reason
        lastMark = ImportMark.FINISHED
        lastHint = "failed"
        refreshStage()
        return snapshot()
    }

    /** 判据③：重复收口只认 runningId；收口后计入 dupCount。 */
    private fun onMarkDuplicate(id: String): ImportState {
        if (runningId != id) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "dup-not-running"
            return snapshot()
        }
        val row = rows.find { it.task.id == id }
        if (row == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ImportMark.REJECTED
            lastHint = "dup-row-missing"
            return snapshot()
        }
        row.status = ImportStatus.DUPLICATE
        runningId = null
        lastMark = ImportMark.DUPLICATE
        lastHint = "marked-duplicate"
        refreshStage()
        return snapshot()
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): ImportState {
        rows.clear()
        runningId = null
        reason = null
        lastMark = ImportMark.PLAIN
        lastHint = null
        refreshStage()
        return snapshot()
    }

    /** 快照对账：计数严格按当前状态条数推导，避免重复累加。 */
    private fun snapshot(): ImportState {
        state = ImportState(
            tasks = rows.map { it.task },
            runningId = runningId,
            doneCount = rows.count { it.status == ImportStatus.DONE },
            failCount = rows.count { it.status == ImportStatus.FAILED },
            dupCount = rows.count { it.status == ImportStatus.DUPLICATE },
        )
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 预留，常规事件不落 Failed。 */
    private fun refreshStage() {
        if (stage == ImportStage.Failed) return
        stage = when {
            stats.preemptedCount > 0 -> ImportStage.Degraded
            rows.isEmpty() -> ImportStage.Empty
            else -> ImportStage.Ready
        }
    }
}
