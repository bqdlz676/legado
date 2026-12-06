package io.legado.app.core.host.backupsync

import io.legado.app.core.host.backupsync.BYTES_CAP
import io.legado.app.core.host.backupsync.BackupSyncStats
import io.legado.app.core.host.backupsync.SyncEntry
import io.legado.app.core.host.backupsync.SyncEvent
import io.legado.app.core.host.backupsync.SyncMark
import io.legado.app.core.host.backupsync.SyncPhase
import io.legado.app.core.host.backupsync.SyncState

/**
 * 备份同步迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 修订号比对：本地新于远端需上传，远端新于本地需下载，同号异指纹判冲突，同号同指纹跳过（判据①）；
 * - 冲突未解决前 Upload / Download 一律拒收（判据②）；
 * - 搬运字节累加，负值或超 [BYTES_CAP] 截断计 clamped（判据③）；
 * - 一次比对后既无待办也无冲突直接落 DONE，计 noop（判据④）；
 * - 冲突解决后移出 conflicts，剩 0 回 IDLE（判据⑤）；
 * - 六态迁移；有 skip 或钳制即 Degraded（判据⑥）。
 *
 * 边界兜底：条目缺侧修订号记 -1L；Fail 不清空既有清单；本迁移器不读文件系统与网络。
 */
class BackupSyncHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SyncState = SyncState.Empty
        private set

    /** 当前同步阶段（六态之一）。 */
    var phase: SyncPhase = SyncPhase.IDLE
        private set

    /** Degraded 标记：本包出现过 skip 或钳制即为 true。 */
    val degraded: Boolean
        get() = stats.skippedCount > 0 || stats.clampedCount > 0

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SyncMark = SyncMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BackupSyncStats = BackupSyncStats.Empty
        private set

    private val entries: MutableMap<String, SyncEntry> = mutableMapOf()
    private val conflicts: MutableSet<String> = mutableSetOf()
    private var bytesMoved: Long = 0L
    private var failed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SyncEvent): SyncState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = SyncMark.PLAIN
        if (failed && event !is SyncEvent.Reset) {
            reject()
            return snapshot()
        }
        return when (event) {
            is SyncEvent.Scan -> onScan(event.local, event.remote)
            is SyncEvent.Upload -> onUpload(event.key, event.bytes)
            is SyncEvent.Download -> onDownload(event.key, event.bytes)
            is SyncEvent.ResolveConflict -> onResolveConflict(event.key, event.takeLocal)
            is SyncEvent.Fail -> onFail(event.reason)
            SyncEvent.Reset -> onReset()
        }
    }

    private fun onScan(local: List<SyncEntry>, remote: List<SyncEntry>): SyncState {
        val localMap = local.associateBy { it.key }
        val remoteMap = remote.associateBy { it.key }
        entries.clear()
        conflicts.clear()
        var skipped = 0
        var pending = false
        for (key in localMap.keys + remoteMap.keys) {
            val left = localMap[key]
            val right = remoteMap[key]
            val localRev = left?.localRev ?: -1L
            val remoteRev = right?.remoteRev ?: -1L
            val hash = left?.hash ?: right?.hash ?: ""
            val entry = SyncEntry(key = key, localRev = localRev, remoteRev = remoteRev, hash = hash)
            entries[key] = entry
            val hashConflict = localRev == remoteRev && left != null && right != null && left.hash != right.hash
            if (hashConflict) {
                conflicts.add(key)
            } else if (localRev == remoteRev) {
                skipped += 1
            }
            if (localRev > remoteRev || remoteRev > localRev) {
                pending = true
            }
        }
        if (conflicts.isEmpty() && !pending) {
            stats = stats.copy(noopCount = stats.noopCount + 1)
        }
        stats = stats.copy(skippedCount = stats.skippedCount + skipped)
        stats = stats.copy(successCount = stats.successCount + 1)
        phase = derivePhase()
        return snapshot()
    }

    private fun onUpload(key: String, bytes: Long): SyncState {
        if (key in conflicts) {
            reject()
            return snapshot()
        }
        val entry = entries[key]
        if (entry == null || entry.localRev <= entry.remoteRev) {
            reject()
            return snapshot()
        }
        acceptBytes(bytes)
        entries[key] = entry.copy(remoteRev = entry.localRev)
        lastMark = SyncMark.UPLOAD
        stats = stats.copy(successCount = stats.successCount + 1)
        phase = derivePhase()
        return snapshot()
    }

    private fun onDownload(key: String, bytes: Long): SyncState {
        if (key in conflicts) {
            reject()
            return snapshot()
        }
        val entry = entries[key]
        if (entry == null || entry.remoteRev <= entry.localRev) {
            reject()
            return snapshot()
        }
        acceptBytes(bytes)
        entries[key] = entry.copy(localRev = entry.remoteRev)
        lastMark = SyncMark.DOWNLOAD
        stats = stats.copy(successCount = stats.successCount + 1)
        phase = derivePhase()
        return snapshot()
    }

    private fun onResolveConflict(key: String, takeLocal: Boolean): SyncState {
        if (key !in conflicts) {
            reject()
            return snapshot()
        }
        val entry = entries[key]
        if (entry == null) {
            reject()
            return snapshot()
        }
        conflicts.remove(key)
        val resolved = if (takeLocal) {
            entry.copy(remoteRev = entry.localRev)
        } else {
            entry.copy(localRev = entry.remoteRev)
        }
        entries[key] = resolved
        stats = stats.copy(resolvedCount = stats.resolvedCount + 1)
        lastMark = SyncMark.RESOLVED
        stats = stats.copy(successCount = stats.successCount + 1)
        phase = if (conflicts.isEmpty()) SyncPhase.IDLE else SyncPhase.CONFLICT
        return snapshot()
    }

    private fun onFail(reason: String): SyncState {
        failed = true
        this.reason = reason
        lastMark = SyncMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        phase = SyncPhase.FAILED
        return snapshot()
    }

    private fun onReset(): SyncState {
        entries.clear()
        conflicts.clear()
        bytesMoved = 0L
        failed = false
        reason = null
        phase = SyncPhase.IDLE
        return snapshot()
    }

    /** 字节累加：负值不计入；超上限截到上限；两类越界均记 clamped。 */
    private fun acceptBytes(bytes: Long) {
        if (bytes < 0L) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SyncMark.CLAMPED
            return
        }
        val projected = bytesMoved + bytes
        if (projected > BYTES_CAP) {
            bytesMoved = BYTES_CAP
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SyncMark.CLAMPED
        } else {
            bytesMoved = projected
        }
    }

    private fun derivePhase(): SyncPhase {
        if (conflicts.isNotEmpty()) {
            return SyncPhase.CONFLICT
        }
        var pendingUpload = false
        var pendingDownload = false
        for (entry in entries.values) {
            if (entry.localRev > entry.remoteRev) {
                pendingUpload = true
            }
            if (entry.remoteRev > entry.localRev) {
                pendingDownload = true
            }
        }
        return when {
            pendingUpload -> SyncPhase.UPLOADING
            pendingDownload -> SyncPhase.DOWNLOADING
            else -> SyncPhase.DONE
        }
    }

    private fun reject() {
        lastMark = SyncMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun snapshot(): SyncState {
        state = SyncState(
            phase = phase,
            entries = entries.values.toList(),
            conflicts = conflicts.toList(),
            bytesMoved = bytesMoved,
        )
        return state
    }
}
