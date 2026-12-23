package io.legado.app.core.host.backupworker

import io.legado.app.core.host.backupworker.BackupWorkerEvent
import io.legado.app.core.host.backupworker.BackupWorkerMark
import io.legado.app.core.host.backupworker.BackupWorkerStats
import io.legado.app.core.host.backupworker.WorkChunk
import io.legado.app.core.host.backupworker.WorkPhase
import io.legado.app.core.host.backupworker.WorkState

/**
 * 备份分片工作状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：totalBytes = 所有 chunk bytes 之和，负数按 0 计并计 invalid；
 * - 判据②：[BackupWorkerEvent.ChunkDone] 对不存在或已完成 id 被拒计 rejected；
 * - 判据③：doneBytes 累加不超过 totalBytes，超出钳制并计 clamped；
 * - 判据④：PAUSED 下 [BackupWorkerEvent.ChunkDone] 被丢弃计 rejected，[BackupWorkerEvent.Resume] 回 RUNNING；
 * - 判据⑤：全部分片完成自动进 DONE 计 finished；
 * - 判据⑥：五态 [WorkPhase] 如上；Degraded = 有 invalid / clamped。
 */
class BackupWorkerHost {

    /** 当前工作快照（不可变，外部只读）。 */
    var state: WorkState = WorkState(WorkPhase.IDLE, emptyList(), 0L, 0L)
        private set

    /** 当前相位；与 state.phase 同值，便于直接读取。 */
    var phase: WorkPhase = WorkPhase.IDLE
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BackupWorkerMark = BackupWorkerMark.PLAIN
        private set

    /** 降级标记：出现过 invalid / clamped 即为 true，复位只走 Reset 或重建 Host。 */
    var degraded: Boolean = false
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BackupWorkerStats = BackupWorkerStats.Empty
        private set

    /** 内部分片清单（可变，迁移后对外输出不可变快照）。 */
    private val chunks: MutableList<WorkChunk> = mutableListOf()

    /** 计划总字节（负数已按 0 收）。 */
    private var totalBytes: Long = 0L

    /** 已完成累计字节，恒 ≤ totalBytes。 */
    private var doneBytes: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BackupWorkerEvent): WorkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BackupWorkerEvent.Plan -> onPlan(event.chunks)
            BackupWorkerEvent.Start -> onStart()
            is BackupWorkerEvent.ChunkDone -> onChunkDone(event.id)
            BackupWorkerEvent.Pause -> onPause()
            BackupWorkerEvent.Resume -> onResume()
            is BackupWorkerEvent.Fail -> onFail(event.reason)
            BackupWorkerEvent.Reset -> onReset()
        }
    }

    private fun onPlan(plan: List<WorkChunk>): WorkState {
        var invalidChunks = 0
        var sum: Long = 0L
        chunks.clear()
        plan.forEach { chunk ->
            val safeBytes = if (chunk.bytes < 0L) {
                invalidChunks += 1
                0L
            } else {
                chunk.bytes
            }
            sum += safeBytes
            chunks.add(chunk.copy(bytes = safeBytes, done = false))
        }
        totalBytes = sum
        doneBytes = 0L
        reason = null
        phase = WorkPhase.IDLE
        if (invalidChunks > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalidChunks)
            degraded = true
            lastMark = BackupWorkerMark.INVALID
        } else {
            lastMark = BackupWorkerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onStart(): WorkState {
        if (chunks.isEmpty()) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BackupWorkerMark.REJECTED
            publish()
            return state
        }
        phase = WorkPhase.RUNNING
        lastMark = BackupWorkerMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onChunkDone(id: String): WorkState {
        // 判据④：PAUSED 下 ChunkDone 被丢弃；其余非运行相位同样不接单。
        if (phase != WorkPhase.RUNNING) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BackupWorkerMark.REJECTED
            publish()
            return state
        }
        val index = chunks.indexOfFirst { it.id == id }
        if (index < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BackupWorkerMark.REJECTED
            publish()
            return state
        }
        val chunk = chunks[index]
        if (chunk.done) {
            // 判据②：已完成 id 重复报完成被拒。
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BackupWorkerMark.REJECTED
            publish()
            return state
        }
        chunks[index] = chunk.copy(done = true)
        var raw = doneBytes + chunk.bytes
        var clamped = false
        if (raw > totalBytes) {
            raw = totalBytes
            clamped = true
        }
        doneBytes = raw
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            degraded = true
            lastMark = BackupWorkerMark.CLAMPED
        } else {
            lastMark = BackupWorkerMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        if (chunks.all { it.done }) {
            phase = WorkPhase.DONE
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = BackupWorkerMark.FINISHED
        }
        publish()
        return state
    }

    private fun onPause(): WorkState {
        if (phase != WorkPhase.RUNNING) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BackupWorkerMark.REJECTED
            publish()
            return state
        }
        phase = WorkPhase.PAUSED
        lastMark = BackupWorkerMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onResume(): WorkState {
        if (phase != WorkPhase.PAUSED) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = BackupWorkerMark.REJECTED
            publish()
            return state
        }
        phase = WorkPhase.RUNNING
        lastMark = BackupWorkerMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onFail(reason: String): WorkState {
        this.reason = reason
        phase = WorkPhase.FAILED
        lastMark = BackupWorkerMark.PLAIN
        publish()
        return state
    }

    private fun onReset(): WorkState {
        chunks.clear()
        totalBytes = 0L
        doneBytes = 0L
        reason = null
        degraded = false
        phase = WorkPhase.IDLE
        lastMark = BackupWorkerMark.PLAIN
        publish()
        return state
    }

    /** 把内部可变表归约为不可变快照对外发布。 */
    private fun publish() {
        state = WorkState(
            phase = phase,
            chunks = chunks.toList(),
            totalBytes = totalBytes,
            doneBytes = doneBytes,
        )
    }
}
